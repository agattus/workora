package com.workora.company;

import com.fasterxml.jackson.databind.JsonNode;
import com.workora.WorkoraIntegrationTest;
import com.workora.company.domain.Company;
import com.workora.company.repo.CompanyRepository;
import com.workora.identity.domain.Membership;
import com.workora.identity.domain.RoleCode;
import com.workora.identity.domain.UserAccount;
import com.workora.identity.repo.MembershipRepository;
import com.workora.identity.repo.RoleRepository;
import com.workora.identity.repo.UserAccountRepository;
import com.workora.tenant.Tenant;
import com.workora.tenant.TenantRepository;
import com.workora.tenant.TenantStatus;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.MvcResult;

import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class CompanyApiTest extends WorkoraIntegrationTest {

    private static final byte[] PNG = new byte[] {
            (byte) 0x89, 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A, 0x00, 0x01
    };
    private static final byte[] JPEG = new byte[] {
            (byte) 0xFF, (byte) 0xD8, (byte) 0xFF, 0x00, 0x01
    };

    @Autowired
    private TenantRepository tenantRepository;
    @Autowired
    private CompanyRepository companyRepository;
    @Autowired
    private UserAccountRepository userAccountRepository;
    @Autowired
    private MembershipRepository membershipRepository;
    @Autowired
    private RoleRepository roleRepository;
    @Autowired
    private PasswordEncoder passwordEncoder;

    @Test
    void blankOptionalEmailIsAcceptedAndInvalidEmailIsRejected() throws Exception {
        String token = ownerToken();
        mockMvc.perform(put("/api/v1/company")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(payload("\"email\":\"\"")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.email").doesNotExist());

        mockMvc.perform(put("/api/v1/company")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(payload("\"email\":\"not-an-email\"")))
                .andExpect(status().isBadRequest());
    }

    @Test
    void rejectsInvalidWebsiteCurrencyTimezoneAndRequiredFields() throws Exception {
        String token = ownerToken();
        mockMvc.perform(put("/api/v1/company")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(payload("\"website\":\"not-a-url\"")))
                .andExpect(status().isBadRequest());

        mockMvc.perform(put("/api/v1/company")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(payload("\"currency\":\"ZZZ\"")))
                .andExpect(status().isBadRequest());

        mockMvc.perform(put("/api/v1/company")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(payload("\"timezone\":\"Not/AZone\"")))
                .andExpect(status().isBadRequest());

        mockMvc.perform(put("/api/v1/company")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "legalName":"",
                                  "displayName":"A",
                                  "financialYearStartMonth":4,
                                  "currency":"INR",
                                  "dateFormat":"DD/MM/YYYY",
                                  "language":"en",
                                  "timezone":"Asia/Kolkata"
                                }
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.code").value("VALIDATION_ERROR"));
    }

    @Test
    void rejectsUnsupportedSettingsAndAcceptsEmptySettings() throws Exception {
        String token = ownerToken();
        mockMvc.perform(put("/api/v1/company")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(payload("\"settings\":{}")))
                .andExpect(status().isOk());

        mockMvc.perform(put("/api/v1/company")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(payload("\"settings\":{\"secretFlag\":true}")))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.code").value("UNSUPPORTED_SETTING"));
    }

    @Test
    void logoSignatureSizeReplacementRemovalAndAudit() throws Exception {
        JsonNode session = bootstrap("Logo Co", "Owner L", "logo-owner@example.com", "ChangeMe_123");
        String token = session.path("accessToken").asText();
        UUID tenantId = UUID.fromString(session.path("user").path("tenantId").asText());

        mockMvc.perform(multipart("/api/v1/company/logo")
                        .file(new MockMultipartFile("file", "logo.png", "image/png", "not-an-image".getBytes()))
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.code").value("INVALID_FILE_TYPE"));

        byte[] oversized = new byte[1_000_001];
        System.arraycopy(PNG, 0, oversized, 0, PNG.length);
        mockMvc.perform(multipart("/api/v1/company/logo")
                        .file(new MockMultipartFile("file", "logo.png", "image/png", oversized))
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isBadRequest());

        mockMvc.perform(multipart("/api/v1/company/logo")
                        .file(new MockMultipartFile("file", "logo.png", "image/png", PNG))
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.hasLogo").value(true));

        Path png = Path.of("./target/test-storage", tenantId.toString(), "logo.png");
        Path jpg = Path.of("./target/test-storage", tenantId.toString(), "logo.jpg");
        assertTrue(Files.exists(png));

        mockMvc.perform(multipart("/api/v1/company/logo")
                        .file(new MockMultipartFile("file", "logo.jpg", "image/jpeg", JPEG))
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk());
        assertFalse(Files.exists(png));
        assertTrue(Files.exists(jpg));

        mockMvc.perform(get("/api/v1/company/logo").header("Authorization", "Bearer " + token))
                .andExpect(status().isOk());

        mockMvc.perform(delete("/api/v1/company/logo").header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.hasLogo").value(false));
        assertFalse(Files.exists(jpg));

        mockMvc.perform(get("/api/v1/audit-logs").header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data[?(@.action=='COMPANY_LOGO_UPDATED')]").isNotEmpty())
                .andExpect(jsonPath("$.data[?(@.action=='COMPANY_LOGO_REMOVED')]").isNotEmpty());
    }

    @Test
    void readOnlyUsersCannotWriteAndExpiredLogoDownloadIsUnauthorized() throws Exception {
        JsonNode owner = bootstrap("Perm Co", "Owner P", "perm-owner@example.com", "ChangeMe_123");
        String ownerToken = owner.path("accessToken").asText();
        MvcResult invite = mockMvc.perform(post("/api/v1/invitations")
                        .header("Authorization", "Bearer " + ownerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"email":"reader@example.com","role":"EMPLOYEE"}
                                """))
                .andExpect(status().isOk())
                .andReturn();
        String link = objectMapper.readTree(invite.getResponse().getContentAsString())
                .path("data").path("developmentLink").asText();
        String inviteToken = link.substring(link.lastIndexOf('/') + 1);
        MvcResult accepted = mockMvc.perform(post("/api/v1/invitations/accept")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"token":"%s","fullName":"Reader","password":"ChangeMe_123"}
                                """.formatted(inviteToken)))
                .andExpect(status().isOk())
                .andReturn();
        String employeeToken = objectMapper.readTree(accepted.getResponse().getContentAsString())
                .path("data").path("accessToken").asText();

        mockMvc.perform(get("/api/v1/company").header("Authorization", "Bearer " + employeeToken))
                .andExpect(status().isOk());
        mockMvc.perform(put("/api/v1/company")
                        .header("Authorization", "Bearer " + employeeToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(payload("\"email\":\"reader@example.com\"")))
                .andExpect(status().isForbidden());
        mockMvc.perform(multipart("/api/v1/company/logo")
                        .file(new MockMultipartFile("file", "logo.png", "image/png", PNG))
                        .header("Authorization", "Bearer " + employeeToken))
                .andExpect(status().isForbidden());
        mockMvc.perform(delete("/api/v1/company/logo").header("Authorization", "Bearer " + employeeToken))
                .andExpect(status().isForbidden());

        mockMvc.perform(get("/api/v1/company/logo").header("Authorization", "Bearer expired-token"))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/v1/company/logo"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void companyAndLogoStayInsideTheAuthenticatedTenant() throws Exception {
        JsonNode tenantA = bootstrap("Alpha Co", "Owner A", "alpha-owner@example.com", "ChangeMe_123");
        String tokenA = tenantA.path("accessToken").asText();

        Instant now = Instant.now();
        Tenant tenantB = tenantRepository.save(new Tenant(UUID.randomUUID(), "Beta Co", "beta-co-logo", TenantStatus.ACTIVE, now));
        Company companyB = companyRepository.save(new Company(UUID.randomUUID(), tenantB.getId(), "Beta Co", "Beta Co", now));
        Path betaLogo = Path.of("./target/test-storage", tenantB.getId().toString(), "logo.png");
        Files.createDirectories(betaLogo.getParent());
        Files.write(betaLogo, PNG);
        companyB.updateLogo(tenantB.getId() + "/logo.png", "image/png", now);
        companyRepository.saveAndFlush(companyB);
        UserAccount userB = userAccountRepository.save(new UserAccount(
                UUID.randomUUID(), "beta-owner@example.com", passwordEncoder.encode("ChangeMe_123"), "Owner B", null, now));
        membershipRepository.save(new Membership(
                UUID.randomUUID(), tenantB.getId(), userB, roleRepository.findByCode(RoleCode.OWNER).orElseThrow(), now));

        mockMvc.perform(get("/api/v1/company").header("Authorization", "Bearer " + tokenA))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.displayName").value("Alpha Co"));
        mockMvc.perform(get("/api/v1/company/logo").header("Authorization", "Bearer " + tokenA))
                .andExpect(status().isNotFound());

        JsonNode tenantBLogin = login("beta-owner@example.com", "ChangeMe_123");
        mockMvc.perform(get("/api/v1/company/logo")
                        .header("Authorization", "Bearer " + tenantBLogin.path("accessToken").asText()))
                .andExpect(status().isOk());
    }

    @Test
    void staleVersionIsRejectedAndSuccessfulUpdateIsAudited() throws Exception {
        String token = ownerToken();
        MvcResult current = mockMvc.perform(get("/api/v1/company").header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andReturn();
        long version = objectMapper.readTree(current.getResponse().getContentAsString()).path("data").path("version").asLong();

        mockMvc.perform(put("/api/v1/company")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(payload("\"version\":" + version)))
                .andExpect(status().isOk());

        mockMvc.perform(put("/api/v1/company")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(payload("\"version\":" + version)))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.error.code").value("STALE_VERSION"));

        mockMvc.perform(get("/api/v1/audit-logs").header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data[?(@.action=='COMPANY_UPDATED')]").isNotEmpty());
    }

    private String ownerToken() throws Exception {
        return bootstrap("Validate Co", "Owner V", "validate-owner@example.com", "ChangeMe_123")
                .path("accessToken").asText();
    }

    private String payload(String extra) {
        return """
                {
                  "legalName":"Validate Co Private Limited",
                  "displayName":"Validate Co",
                  "financialYearStartMonth":4,
                  "currency":"INR",
                  "dateFormat":"DD/MM/YYYY",
                  "language":"en",
                  "timezone":"Asia/Kolkata",
                  %s
                }
                """.formatted(extra);
    }
}
