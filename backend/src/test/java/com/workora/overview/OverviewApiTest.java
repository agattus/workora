package com.workora.overview;

import com.fasterxml.jackson.databind.JsonNode;
import com.workora.WorkoraIntegrationTest;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MvcResult;

import static org.hamcrest.Matchers.greaterThan;
import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.hasSize;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class OverviewApiTest extends WorkoraIntegrationTest {

    @Test
    void overviewUsesPersistedCompanyMembersInvitationsAndAuditLogs() throws Exception {
        JsonNode session = bootstrap("Northline Works", "Asha Rao", "asha@example.com", "ChangeMe_123");
        String token = session.path("accessToken").asText();

        mockMvc.perform(get("/api/v1/overview").header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.companyName").value("Northline Works"))
                .andExpect(jsonPath("$.data.activeMembers").value(1))
                .andExpect(jsonPath("$.data.pendingInvitations").value(0))
                .andExpect(jsonPath("$.data.profileCompletenessPercent").value(31))
                .andExpect(jsonPath("$.data.companyProfileComplete").value(false))
                .andExpect(jsonPath("$.data.incompleteFields[*].key", hasItem("logo")))
                .andExpect(jsonPath("$.data.incompleteFields[*].key", hasItem("addressLine1")))
                .andExpect(jsonPath("$.data.incompleteFields[*].key", hasItem("taxRegistrationNumber")))
                .andExpect(jsonPath("$.data.onboarding", hasSize(5)))
                .andExpect(jsonPath("$.data.onboarding[0].id").value("complete_company_profile"))
                .andExpect(jsonPath("$.data.onboarding[0].complete").value(false))
                .andExpect(jsonPath("$.data.onboarding[1].complete").value(false))
                .andExpect(jsonPath("$.data.onboarding[2].complete").value(true))
                .andExpect(jsonPath("$.data.onboarding[3].complete").value(false))
                .andExpect(jsonPath("$.data.onboarding[4].complete").value(false))
                .andExpect(jsonPath("$.data.recentActivity.length()", greaterThan(0)))
                .andExpect(jsonPath("$.data.recentActivity[0].summary").isNotEmpty())
                .andExpect(jsonPath("$.data.recentActivity[0].action").value("COMPANY_BOOTSTRAPPED"))
                .andExpect(jsonPath("$.data.recentActivity[0].ipAddress").doesNotExist());

        mockMvc.perform(put("/api/v1/company")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "legalName":"Northline Works Private Limited",
                                  "displayName":"Northline Works",
                                  "addressLine1":"12 Residency Road",
                                  "city":"Bengaluru",
                                  "state":"Karnataka",
                                  "postalCode":"560025",
                                  "country":"India",
                                  "phone":"08040001000",
                                  "email":"hello@northline.example",
                                  "taxRegistrationNumber":"29ABCDE1234F1Z5",
                                  "businessType":"Construction",
                                  "financialYearStartMonth":4,
                                  "currency":"INR",
                                  "dateFormat":"DD/MM/YYYY",
                                  "language":"en",
                                  "timezone":"Asia/Kolkata",
                                  "settings":{}
                                }
                                """))
                .andExpect(status().isOk());

        mockMvc.perform(post("/api/v1/invitations")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"email":"lee@example.com","role":"EMPLOYEE"}
                                """))
                .andExpect(status().isOk());

        mockMvc.perform(get("/api/v1/overview").header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.pendingInvitations").value(1))
                .andExpect(jsonPath("$.data.profileCompletenessPercent").value(92))
                .andExpect(jsonPath("$.data.incompleteFields", hasSize(1)))
                .andExpect(jsonPath("$.data.incompleteFields[0].key").value("logo"))
                .andExpect(jsonPath("$.data.onboarding[1].complete").value(true))
                .andExpect(jsonPath("$.data.onboarding[3].complete").value(true))
                .andExpect(jsonPath("$.data.onboarding[4].complete").value(true))
                .andExpect(jsonPath("$.data.recentActivity[*].action", hasItem("COMPANY_UPDATED")))
                .andExpect(jsonPath("$.data.recentActivity[*].action", hasItem("MEMBER_INVITED")));
    }

    @Test
    void overviewRequiresAuthentication() throws Exception {
        mockMvc.perform(get("/api/v1/overview"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void searchRequiresMembersReadAndReturnsPeopleOnly() throws Exception {
        JsonNode session = bootstrap("Search Co", "Owner S", "owner-search@example.com", "ChangeMe_123");
        String token = session.path("accessToken").asText();

        mockMvc.perform(get("/api/v1/search").param("q", "Owner").header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data[0].type").value("member"))
                .andExpect(jsonPath("$.data[0].title").value("Owner S"));

        mockMvc.perform(get("/api/v1/search").param("q", "Owner"))
                .andExpect(status().isUnauthorized());
    }
}
