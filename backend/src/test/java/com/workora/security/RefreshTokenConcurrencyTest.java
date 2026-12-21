package com.workora.security;

import com.workora.WorkoraIntegrationTest;
import com.workora.identity.domain.RefreshToken;
import com.workora.identity.repo.RefreshTokenRepository;
import jakarta.servlet.http.Cookie;
import org.junit.jupiter.api.RepeatedTest;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.test.web.servlet.MvcResult;

import javax.sql.DataSource;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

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

    @Autowired
    private DataSource dataSource;

    @Autowired
    private TokenHasher tokenHasher;

    @RepeatedTest(20)
    void concurrentRefreshConsumesTheCookieOnce() throws Exception {
        Cookie original = loginCookie("race-" + System.nanoTime() + "@example.com");
        ConcurrentRefresh result = refreshTwice(original);
        List<Integer> statuses = result.statuses();
        Cookie winner = result.winner();

        assertEquals(1, statuses.stream().filter(code -> code == 200).count());
        assertEquals(1, statuses.stream().filter(code -> code == 401).count());

        Integer active = jdbcTemplate.queryForObject(
                "select count(*) from refresh_tokens where revoked_at is null", Integer.class);
        Integer consumed = jdbcTemplate.queryForObject(
                "select count(*) from refresh_tokens where replaced_by is not null", Integer.class);
        assertEquals(1, consumed);
        assertEquals(2, active, "Bootstrap token and the winner replacement must remain active");
        Integer loginFamilyActive = jdbcTemplate.queryForObject(
                """
                select count(*) from refresh_tokens
                where revoked_at is null
                  and family_id = (select family_id from refresh_tokens where replaced_by is not null)
                """,
                Integer.class);
        assertEquals(1, loginFamilyActive);
        mockMvc.perform(post("/api/v1/auth/refresh").cookie(winner)).andExpect(status().isOk());
    }

    @Test
    void concurrentLoserDoesNotRevokeTheWinnerReplacement() throws Exception {
        Cookie original = loginCookie("winner-stays@example.com");
        ConcurrentRefresh result = refreshTwice(original);
        assertEquals(1, result.successes());
        mockMvc.perform(post("/api/v1/auth/refresh").cookie(result.winner())).andExpect(status().isOk());
    }

    @Test
    void lockWaitLoserDoesNotRevokeTheWinnerReplacement() throws Exception {
        Cookie original = loginCookie("lock-wait@example.com");
        CountDownLatch locked = new CountDownLatch(1);
        CountDownLatch release = new CountDownLatch(1);
        Thread holder = new Thread(() -> holdRefreshTokenLock(original.getValue(), locked, release));
        holder.start();
        assertTrue(locked.await(5, TimeUnit.SECONDS));

        ExecutorService pool = Executors.newFixedThreadPool(2);
        try {
            Callable<MvcResult> refresh = () -> mockMvc.perform(post("/api/v1/auth/refresh").cookie(original)).andReturn();
            Future<MvcResult> first = pool.submit(refresh);
            Future<MvcResult> second = pool.submit(refresh);
            Thread.sleep(200);
            release.countDown();
            holder.join(5000);

            List<Integer> statuses = List.of(first.get().getResponse().getStatus(), second.get().getResponse().getStatus());
            Cookie winner = first.get().getResponse().getStatus() == 200
                    ? first.get().getResponse().getCookie("workora_refresh")
                    : second.get().getResponse().getCookie("workora_refresh");
            assertEquals(1, statuses.stream().filter(code -> code == 200).count());
            assertEquals(1, statuses.stream().filter(code -> code == 401).count());
            mockMvc.perform(post("/api/v1/auth/refresh").cookie(winner)).andExpect(status().isOk());
        } finally {
            release.countDown();
            pool.shutdownNow();
        }
    }

    @Test
    void reuseAfterConcurrentRotationRevokesTheFamily() throws Exception {
        Cookie original = loginCookie("reuse-after-race@example.com");
        ConcurrentRefresh result = refreshTwice(original);
        assertEquals(1, result.successes());
        MvcResult winnerRotation = mockMvc.perform(post("/api/v1/auth/refresh").cookie(result.winner()))
                .andExpect(status().isOk())
                .andReturn();
        Cookie latest = winnerRotation.getResponse().getCookie("workora_refresh");

        mockMvc.perform(post("/api/v1/auth/refresh").cookie(original))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(post("/api/v1/auth/refresh").cookie(latest))
                .andExpect(status().isUnauthorized());

        Integer reusedFamilyActive = jdbcTemplate.queryForObject(
                """
                select count(*) from refresh_tokens
                where revoked_at is null
                  and family_id = (
                    select family_id from refresh_tokens
                    where replaced_by is not null
                    order by created_at
                    limit 1
                  )
                """,
                Integer.class);
        assertEquals(0, reusedFamilyActive);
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

    private void holdRefreshTokenLock(String rawToken, CountDownLatch locked, CountDownLatch release) {
        try (Connection connection = dataSource.getConnection()) {
            connection.setAutoCommit(false);
            try (PreparedStatement statement = connection.prepareStatement(
                    "select id from refresh_tokens where token_hash = ? for update")) {
                statement.setString(1, tokenHasher.hash(rawToken));
                statement.executeQuery();
                locked.countDown();
                release.await(5, TimeUnit.SECONDS);
            }
            connection.commit();
        } catch (Exception ex) {
            throw new IllegalStateException(ex);
        }
    }

    private ConcurrentRefresh refreshTwice(Cookie original) throws Exception {
        CountDownLatch locked = new CountDownLatch(1);
        CountDownLatch release = new CountDownLatch(1);
        Thread holder = new Thread(() -> holdRefreshTokenLock(original.getValue(), locked, release));
        holder.start();
        if (!locked.await(5, TimeUnit.SECONDS)) {
            release.countDown();
            throw new IllegalStateException("Could not lock the refresh token row");
        }

        ExecutorService pool = Executors.newFixedThreadPool(2);
        try {
            Callable<MvcResult> refresh = () -> mockMvc.perform(post("/api/v1/auth/refresh").cookie(original)).andReturn();
            Future<MvcResult> first = pool.submit(refresh);
            Future<MvcResult> second = pool.submit(refresh);
            waitForBlockedRefreshLockWaiters();
            release.countDown();
            holder.join(5000);

            List<Integer> statuses = new ArrayList<>();
            Cookie winner = null;
            int successes = 0;
            for (Future<MvcResult> future : List.of(first, second)) {
                MvcResult result = future.get();
                statuses.add(result.getResponse().getStatus());
                if (result.getResponse().getStatus() == 200) {
                    successes++;
                    winner = result.getResponse().getCookie("workora_refresh");
                }
            }
            return new ConcurrentRefresh(statuses, winner, successes);
        } finally {
            release.countDown();
            pool.shutdownNow();
        }
    }

    private void waitForBlockedRefreshLockWaiters() throws InterruptedException {
        for (int attempt = 0; attempt < 50; attempt++) {
            Integer waiters = jdbcTemplate.queryForObject(
                    """
                    select count(*) from pg_stat_activity
                    where wait_event_type = 'Lock'
                      and query ilike '%refresh_tokens%'
                    """,
                    Integer.class);
            if (waiters != null && waiters >= 2) {
                return;
            }
            Thread.sleep(20);
        }
        throw new IllegalStateException("Concurrent refresh requests did not wait on the token row lock");
    }

    private record ConcurrentRefresh(List<Integer> statuses, Cookie winner, int successes) {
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
