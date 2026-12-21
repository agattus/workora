package com.workora.identity;

import com.fasterxml.jackson.databind.JsonNode;
import com.workora.WorkoraIntegrationTest;
import jakarta.servlet.http.Cookie;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MvcResult;

import static org.hamcrest.Matchers.not;
import static org.hamcrest.Matchers.blankOrNullString;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.cookie;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class AuthApiTest extends WorkoraIntegrationTest {

    @Test
    void bootstrapLoginRefreshAndLogout() throws Exception {
        JsonNode session = bootstrap("Northline Works", "Asha Rao", "asha@example.com", "ChangeMe_123");
        String access = session.path("accessToken").asText();

        mockMvc.perform(get("/api/v1/auth/me").header("Authorization", "Bearer " + access))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.email").value("asha@example.com"))
                .andExpect(jsonPath("$.data.role").value("OWNER"));

        mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"email":"asha@example.com","password":"wrong-password"}
                                """))
                .andExpect(status().isUnauthorized());

        MvcResult login = mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"email":"asha@example.com","password":"ChangeMe_123"}
                                """))
                .andExpect(status().isOk())
                .andExpect(cookie().exists("workora_refresh"))
                .andReturn();

        Cookie refresh = login.getResponse().getCookie("workora_refresh");
        MvcResult refreshed = mockMvc.perform(post("/api/v1/auth/refresh").cookie(refresh))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.accessToken", not(blankOrNullString())))
                .andReturn();
        Cookie rotated = refreshed.getResponse().getCookie("workora_refresh");

        mockMvc.perform(post("/api/v1/auth/logout").cookie(rotated))
                .andExpect(status().isOk());
    }

    @Test
    void rejectsUnauthenticatedCompanyAccess() throws Exception {
        mockMvc.perform(get("/api/v1/company"))
                .andExpect(status().isUnauthorized());
    }
}
