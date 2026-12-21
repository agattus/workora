package com.workora.identity;

import com.fasterxml.jackson.databind.JsonNode;
import com.workora.WorkoraIntegrationTest;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MvcResult;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class AuthorizationApiTest extends WorkoraIntegrationTest {

    @Test
    void employeeCannotInviteOrUpdateCompany() throws Exception {
        JsonNode owner = bootstrap("Gamma Co", "Owner G", "ownerg@example.com", "ChangeMe_123");
        String ownerToken = owner.path("accessToken").asText();

        MvcResult invite = mockMvc.perform(post("/api/v1/invitations")
                        .header("Authorization", "Bearer " + ownerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"email":"worker@example.com","role":"EMPLOYEE"}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.developmentLink").isNotEmpty())
                .andReturn();
        String link = objectMapper.readTree(invite.getResponse().getContentAsString())
                .path("data").path("developmentLink").asText();
        String token = link.substring(link.lastIndexOf('/') + 1);

        MvcResult accepted = mockMvc.perform(post("/api/v1/invitations/accept")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"token":"%s","fullName":"Worker One","password":"ChangeMe_123"}
                                """.formatted(token)))
                .andExpect(status().isOk())
                .andReturn();
        String employeeToken = objectMapper.readTree(accepted.getResponse().getContentAsString())
                .path("data").path("accessToken").asText();

        mockMvc.perform(post("/api/v1/invitations")
                        .header("Authorization", "Bearer " + employeeToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"email":"other@example.com","role":"EMPLOYEE"}
                                """))
                .andExpect(status().isForbidden());

        mockMvc.perform(put("/api/v1/company")
                        .header("Authorization", "Bearer " + employeeToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "legalName":"Gamma Co",
                                  "displayName":"Gamma Co",
                                  "financialYearStartMonth":4,
                                  "currency":"INR",
                                  "dateFormat":"DD/MM/YYYY",
                                  "language":"en",
                                  "timezone":"Asia/Kolkata"
                                }
                                """))
                .andExpect(status().isForbidden());

        mockMvc.perform(get("/api/v1/company").header("Authorization", "Bearer " + employeeToken))
                .andExpect(status().isOk());
    }
}
