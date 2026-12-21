package com.workora.security;

import com.workora.WorkoraIntegrationTest;
import com.workora.identity.domain.RefreshToken;
import com.workora.identity.repo.RefreshTokenRepository;
import jakarta.servlet.http.Cookie;
import org.junit.jupiter.api.RepeatedTest;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.test.web.servlet.MvcResult;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.reset;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class RefreshTokenConcurrencyTest extends WorkoraIntegrationTest {

    @MockitoSpyBean
    private RefreshTokenRepository refreshTokenRepository;

    @RepeatedTest(8)
    void concurrentRefreshConsumesTheCookieOnce() throws Exception {
        Cookie original = loginCookie("race-" + System.nanoTime() + "@example.com");
        ExecutorService pool = Executors.newFixedThreadPool(2);
        Callable<MvcResult> refresh = () -> mockMvc.perform(post("/api/v1/auth/refresh").cookie(original)).andReturn();
        List<Future<MvcResult>> futures = pool.invokeAll(List.of(refresh, refresh));
        pool.shutdown();

        List<Integer> statuses = new ArrayList<>();
        Cookie winner = null;
        for (Future<MvcResult> future : futures) {
            MvcResult result = future.get();
            statuses.add(result.getResponse().getStatus());
            if (result.getResponse().getStatus() == 200) {
                winner = result.getResponse().getCookie("workora_refresh");
            }
        }
        assertEquals(1, statuses.stream().filter(code -> code == 200).count());
        assertEquals(1, statuses.stream().filter(code -> code == 401).count());

        Integer active = jdbcTemplate.queryForObject(
                "select count(*) from refresh_tokens where revoked_at is null", Integer.class);
        Integer consumed = jdbcTemplate.queryForObject(
                "select count(*) from refresh_tokens where replaced_by is not null", Integer.class);
        assertEquals(1, consumed);
        assertTrue(active <= 2, "Bootstrap and at most one login-family token may remain active");
        Integer loginFamilyActive = jdbcTemplate.queryForObject(
                """
                select count(*) from refresh_tokens
                where revoked_at is null
                  and family_id = (select family_id from refresh_tokens where replaced_by is not null)
                """,
                Integer.class);
        assertTrue(loginFamilyActive <= 1);
        if (winner != null && loginFamilyActive == 1) {
            mockMvc.perform(post("/api/v1/auth/refresh").cookie(winner)).andExpect(status().isOk());
        }
    }

    @Test
    void sequentialReuseRevokesTheTokenFamily() throws Exception {
        Cookie original = loginCookie("reuse-family@example.com");
        MvcResult refreshed = mockMvc.perform(post("/api/v1/auth/refresh").cookie(original))
                .andExpect(status().isOk())
                .andReturn();
        Cookie rotated = refreshed.getResponse().getCookie("workora_refresh");

        mockMvc.perform(post("/api/v1/auth/refresh").cookie(original))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(post("/api/v1/auth/refresh").cookie(rotated))
                .andExpect(status().isUnauthorized());

        Integer reusedFamilyActive = jdbcTemplate.queryForObject(
                """
                select count(*) from refresh_tokens
                where revoked_at is null
                  and family_id = (select family_id from refresh_tokens where replaced_by is not null)
                """,
                Integer.class);
        Integer remainingActive = jdbcTemplate.queryForObject(
                "select count(*) from refresh_tokens where revoked_at is null", Integer.class);
        assertEquals(0, reusedFamilyActive);
        assertEquals(1, remainingActive);
    }

    @Test
    void independentRefreshTokensRotateSeparately() throws Exception {
        bootstrap("Parallel Co", "Owner P", "parallel-owner@example.com", "ChangeMe_123");
        Cookie first = loginCookieExisting("parallel-owner@example.com");
        Cookie second = loginCookieExisting("parallel-owner@example.com");

        mockMvc.perform(post("/api/v1/auth/refresh").cookie(first)).andExpect(status().isOk());
        mockMvc.perform(post("/api/v1/auth/refresh").cookie(second)).andExpect(status().isOk());

        Integer active = jdbcTemplate.queryForObject(
                "select count(*) from refresh_tokens where revoked_at is null", Integer.class);
        Integer families = jdbcTemplate.queryForObject(
                "select count(distinct family_id) from refresh_tokens", Integer.class);
        assertEquals(3, active);
        assertEquals(3, families);
    }

    @Test
    void replacementFailureRollsBackTokenConsumption() throws Exception {
        Cookie original = loginCookie("rollback@example.com");
        doThrow(new IllegalStateException("replacement failed")).when(refreshTokenRepository).save(any(RefreshToken.class));
        try {
            mockMvc.perform(post("/api/v1/auth/refresh").cookie(original))
                    .andExpect(status().isInternalServerError());
        } finally {
            reset(refreshTokenRepository);
        }

        Integer consumed = jdbcTemplate.queryForObject(
                "select count(*) from refresh_tokens where replaced_by is not null", Integer.class);
        Integer active = jdbcTemplate.queryForObject(
                "select count(*) from refresh_tokens where revoked_at is null", Integer.class);
        assertEquals(0, consumed);
        assertEquals(2, active);
        mockMvc.perform(post("/api/v1/auth/refresh").cookie(original)).andExpect(status().isOk());
    }

    @Test
    void passwordResetInvalidatesExistingAccessTokens() throws Exception {
        var session = bootstrap("Reset Token Co", "Owner R", "reset-token@example.com", "ChangeMe_123");
        String access = session.path("accessToken").asText();
        mockMvc.perform(get("/api/v1/auth/me").header("Authorization", "Bearer " + access))
                .andExpect(status().isOk());

        MvcResult requested = mockMvc.perform(post("/api/v1/auth/password-reset/request")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"email":"reset-token@example.com"}
                                """))
                .andExpect(status().isOk())
                .andReturn();
        String link = objectMapper.readTree(requested.getResponse().getContentAsString())
                .path("data").path("developmentLink").asText();
        String resetToken = link.substring(link.lastIndexOf('/') + 1);
        mockMvc.perform(post("/api/v1/auth/password-reset/confirm")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"token":"%s","password":"ChangeMe_456"}
                                """.formatted(resetToken)))
                .andExpect(status().isOk());

        mockMvc.perform(get("/api/v1/auth/me").header("Authorization", "Bearer " + access))
                .andExpect(status().isUnauthorized());
        login("reset-token@example.com", "ChangeMe_456");
    }

    private Cookie loginCookie(String email) throws Exception {
        bootstrap("Cookie Co " + email, "Owner C", email, "ChangeMe_123");
        return loginCookieExisting(email);
    }

    private Cookie loginCookieExisting(String email) throws Exception {
        MvcResult login = mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"email":"%s","password":"ChangeMe_123"}
                                """.formatted(email)))
                .andExpect(status().isOk())
                .andReturn();
        return login.getResponse().getCookie("workora_refresh");
    }
}
