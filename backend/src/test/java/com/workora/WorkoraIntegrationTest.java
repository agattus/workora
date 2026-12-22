package com.workora;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.dao.DataAccessException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
public abstract class WorkoraIntegrationTest {

    @Autowired
    protected MockMvc mockMvc;

    @Autowired
    protected ObjectMapper objectMapper;

    @Autowired
    protected JdbcTemplate jdbcTemplate;

    @BeforeEach
    void cleanDatabase() {
        DataAccessException lastFailure = null;
        for (int attempt = 1; attempt <= 5; attempt++) {
            try {
                jdbcTemplate.execute("""
                        TRUNCATE TABLE tender_requirements, tender_status_history, tenders, worker_attendance, attendance_sheets, workers, daily_site_reports, site_assignments, sites, documents, contracts, project_members, projects, clients,
                        mail_messages, audit_logs, password_reset_tokens, refresh_tokens, invitations,
                        memberships, companies, users, tenants RESTART IDENTITY CASCADE
                        """);
                return;
            } catch (DataAccessException ex) {
                lastFailure = ex;
                if (!isRetryableCleanupFailure(ex) || attempt == 5) {
                    throw ex;
                }
                try {
                    Thread.sleep(50L * attempt);
                } catch (InterruptedException interrupted) {
                    Thread.currentThread().interrupt();
                    throw ex;
                }
            }
        }
        throw lastFailure;
    }

    private boolean isRetryableCleanupFailure(DataAccessException ex) {
        String message = String.valueOf(ex.getMessage()).toLowerCase();
        return message.contains("deadlock") || message.contains("lock timeout") || message.contains("could not obtain lock");
    }

    protected JsonNode bootstrap(String company, String owner, String email, String password) throws Exception {
        String body = """
                {"companyName":"%s","ownerName":"%s","email":"%s","password":"%s"}
                """.formatted(company, owner, email, password);
        MvcResult result = mockMvc.perform(post("/api/v1/auth/bootstrap")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isOk())
                .andReturn();
        return objectMapper.readTree(result.getResponse().getContentAsString()).path("data");
    }

    protected JsonNode login(String email, String password) throws Exception {
        String body = """
                {"email":"%s","password":"%s"}
                """.formatted(email, password);
        MvcResult result = mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isOk())
                .andReturn();
        return objectMapper.readTree(result.getResponse().getContentAsString()).path("data");
    }
}
