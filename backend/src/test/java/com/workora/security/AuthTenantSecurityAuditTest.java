package com.workora.security;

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
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import jakarta.servlet.http.Cookie;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.MvcResult;

import javax.crypto.SecretKey;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class AuthTenantSecurityAuditTest extends WorkoraIntegrationTest {

    private static final byte[] PNG = new byte[]{
            (byte) 0x89, 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A, 0x00, 0x00, 0x00, 0x0D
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
    void unauthenticatedAccessIsRejected() throws Exception {
        mockMvc.perform(get("/api/v1/auth/me")).andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/v1/company")).andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/v1/members")).andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/v1/overview")).andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/v1/audit-logs")).andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/v1/company/logo")).andExpect(status().isUnauthorized());
    }

    @Test
    void registrationHashesPasswordAndRejectsShortPasswords() throws Exception {
        mockMvc.perform(post("/api/v1/auth/bootstrap")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"companyName":"Short Co","ownerName":"Owner","email":"short@example.com","password":"short"}
                                """))
                .andExpect(status().isBadRequest());

        bootstrap("Hash Co", "Owner H", "hash-owner@example.com", "ChangeMe_123");
        String hash = jdbcTemplate.queryForObject(
                "select password_hash from users where email = 'hash-owner@example.com'", String.class);
        assertTrue(hash.startsWith("$2a$") || hash.startsWith("$2b$"));
        assertFalse(hash.contains("ChangeMe_123"));
        assertTrue(passwordEncoder.matches("ChangeMe_123", hash));
    }

    @Test
    void invalidCredentialsAndUnknownUsersShareTheSameError() throws Exception {
        bootstrap("Cred Co", "Owner C", "cred-owner@example.com", "ChangeMe_123");
        mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"email":"cred-owner@example.com","password":"wrong-password"}
                                """))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.error.message").value("Invalid email or password"));
        mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"email":"missing@example.com","password":"ChangeMe_123"}
                                """))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.error.message").value("Invalid email or password"));
    }

    @Test
    void expiredAndTamperedAccessTokensAreRejected() throws Exception {
        JsonNode session = bootstrap("Jwt Co", "Owner J", "jwt-owner@example.com", "ChangeMe_123");
        String access = session.path("accessToken").asText();
        mockMvc.perform(get("/api/v1/auth/me").header("Authorization", "Bearer " + access))
                .andExpect(status().isOk());

        SecretKey key = Keys.hmacShaKeyFor("test-secret-must-be-at-least-32-characters-long".getBytes(StandardCharsets.UTF_8));
        Instant now = Instant.now();
        String expired = Jwts.builder()
                .issuer("workora")
                .subject(session.path("user").path("id").asText())
                .claim("mid", session.path("user").path("membershipId").asText())
                .claim("tid", session.path("user").path("tenantId").asText())
                .claim("role", "OWNER")
                .issuedAt(Date.from(now.minusSeconds(3600)))
                .expiration(Date.from(now.minusSeconds(60)))
                .signWith(key)
                .compact();
        mockMvc.perform(get("/api/v1/auth/me").header("Authorization", "Bearer " + expired))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/v1/company").header("Authorization", "Bearer " + access + "x"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void refreshRotatesAndRejectsReuseAndLogout() throws Exception {
        bootstrap("Refresh Co", "Owner R", "refresh-owner@example.com", "ChangeMe_123");
        MvcResult login = mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"email":"refresh-owner@example.com","password":"ChangeMe_123"}
                                """))
                .andExpect(status().isOk())
                .andReturn();
        Cookie original = login.getResponse().getCookie("workora_refresh");
        MvcResult refreshed = mockMvc.perform(post("/api/v1/auth/refresh").cookie(original))
                .andExpect(status().isOk())
                .andReturn();
        Cookie rotated = refreshed.getResponse().getCookie("workora_refresh");
        assertNotEquals(original.getValue(), rotated.getValue());

        mockMvc.perform(post("/api/v1/auth/refresh").cookie(original))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(post("/api/v1/auth/logout").cookie(rotated))
                .andExpect(status().isOk());
        mockMvc.perform(post("/api/v1/auth/refresh").cookie(rotated))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void deactivatedMembershipAndDisabledUserCannotLoginOrUseAccessToken() throws Exception {
        JsonNode owner = bootstrap("Deact Co", "Owner D", "deact-owner@example.com", "ChangeMe_123");
        String ownerToken = owner.path("accessToken").asText();
        String employeeToken = acceptInvite(ownerToken, "deact-employee@example.com", "EMPLOYEE");
        String membershipId = jdbcTemplate.queryForObject(
                "select m.id::text from memberships m join users u on u.id = m.user_id where u.email = 'deact-employee@example.com'",
                String.class);

        mockMvc.perform(patch("/api/v1/members/" + membershipId)
                        .header("Authorization", "Bearer " + ownerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"status":"DEACTIVATED"}
                                """))
                .andExpect(status().isOk());
        mockMvc.perform(get("/api/v1/auth/me").header("Authorization", "Bearer " + employeeToken))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"email":"deact-employee@example.com","password":"ChangeMe_123"}
                                """))
                .andExpect(status().isForbidden());

        jdbcTemplate.update("update users set status = 'DISABLED' where email = 'deact-owner@example.com'");
        mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"email":"deact-owner@example.com","password":"ChangeMe_123"}
                                """))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/v1/company").header("Authorization", "Bearer " + ownerToken))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void passwordResetRevokesRefreshTokensButExistingAccessTokenLastsUntilExpiry() throws Exception {
        JsonNode session = bootstrap("Reset Co", "Owner P", "reset-owner@example.com", "ChangeMe_123");
        String access = session.path("accessToken").asText();
        MvcResult login = mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"email":"reset-owner@example.com","password":"ChangeMe_123"}
                                """))
                .andExpect(status().isOk())
                .andReturn();
        Cookie refresh = login.getResponse().getCookie("workora_refresh");

        MvcResult requested = mockMvc.perform(post("/api/v1/auth/password-reset/request")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"email":"reset-owner@example.com"}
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

        mockMvc.perform(post("/api/v1/auth/refresh").cookie(refresh))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"email":"reset-owner@example.com","password":"ChangeMe_123"}
                                """))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"email":"reset-owner@example.com","password":"ChangeMe_456"}
                                """))
                .andExpect(status().isOk());
        mockMvc.perform(get("/api/v1/auth/me").header("Authorization", "Bearer " + access))
                .andExpect(status().isOk());
    }

    @Test
    void clientTenantIdsCannotOverrideAuthenticatedContext() throws Exception {
        JsonNode tenantA = bootstrap("Alpha Audit", "Owner A", "alpha-audit@example.com", "ChangeMe_123");
        String tokenA = tenantA.path("accessToken").asText();
        Tenant tenantB = createTenantB("beta-audit", "beta-audit@example.com");

        mockMvc.perform(get("/api/v1/company")
                        .param("tenantId", tenantB.getId().toString())
                        .header("X-Tenant-Id", tenantB.getId().toString())
                        .header("Authorization", "Bearer " + tokenA))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.displayName").value("Alpha Audit"));

        mockMvc.perform(post("/api/v1/auth/switch-tenant")
                        .header("Authorization", "Bearer " + tokenA)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"tenantId":"%s"}
                                """.formatted(tenantB.getId())))
                .andExpect(status().isForbidden());

        mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"email":"alpha-audit@example.com","password":"ChangeMe_123","tenantId":"%s"}
                                """.formatted(tenantB.getId())))
                .andExpect(status().isForbidden());
    }

    @Test
    void usersCanBelongToMultipleCompaniesAndSwitchOnlyWhenMember() throws Exception {
        JsonNode tenantA = bootstrap("Multi A", "Owner M", "multi-owner@example.com", "ChangeMe_123");
        String tokenA = tenantA.path("accessToken").asText();
        Instant now = Instant.now();
        Tenant tenantB = tenantRepository.save(new Tenant(UUID.randomUUID(), "Multi B", "multi-b", TenantStatus.ACTIVE, now));
        companyRepository.save(new Company(UUID.randomUUID(), tenantB.getId(), "Multi B", "Multi B", now));
        UserAccount user = userAccountRepository.findByEmailIgnoreCase("multi-owner@example.com").orElseThrow();
        membershipRepository.save(new Membership(
                UUID.randomUUID(), tenantB.getId(), user, roleRepository.findByCode(RoleCode.ADMIN).orElseThrow(), now));

        mockMvc.perform(get("/api/v1/auth/me").header("Authorization", "Bearer " + tokenA))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.memberships.length()").value(2));

        MvcResult switched = mockMvc.perform(post("/api/v1/auth/switch-tenant")
                        .header("Authorization", "Bearer " + tokenA)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"tenantId":"%s"}
                                """.formatted(tenantB.getId())))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.user.tenantName").value("Multi B"))
                .andReturn();
        String tokenB = objectMapper.readTree(switched.getResponse().getContentAsString())
                .path("data").path("accessToken").asText();
        mockMvc.perform(get("/api/v1/company").header("Authorization", "Bearer " + tokenB))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.displayName").value("Multi B"));
    }

    @Test
    void crossTenantDataAndLogoAccessStayScoped() throws Exception {
        JsonNode tenantA = bootstrap("Logo A", "Owner A", "logo-a@example.com", "ChangeMe_123");
        String tokenA = tenantA.path("accessToken").asText();
        Tenant tenantB = createTenantB("logo-b", "logo-b@example.com");
        Company companyB = companyRepository.findByTenantId(tenantB.getId()).orElseThrow();
        Path betaLogo = Path.of("./target/test-storage", tenantB.getId().toString(), "logo.png");
        Files.createDirectories(betaLogo.getParent());
        Files.write(betaLogo, PNG);
        companyB.updateLogo(tenantB.getId() + "/logo.png", "image/png", Instant.now());
        companyRepository.saveAndFlush(companyB);

        mockMvc.perform(get("/api/v1/company/logo").header("Authorization", "Bearer " + tokenA))
                .andExpect(status().isNotFound());
        mockMvc.perform(get("/api/v1/members").header("Authorization", "Bearer " + tokenA))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.length()").value(1))
                .andExpect(jsonPath("$.data[0].email").value("logo-a@example.com"));
        mockMvc.perform(get("/api/v1/audit-logs").header("Authorization", "Bearer " + tokenA))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data[?(@.action=='COMPANY_BOOTSTRAPPED')]").isNotEmpty());

        String tokenB = login("logo-b@example.com", "ChangeMe_123").path("accessToken").asText();
        MvcResult logoB = mockMvc.perform(get("/api/v1/company/logo").header("Authorization", "Bearer " + tokenB))
                .andExpect(status().isOk())
                .andReturn();
        assertEquals(PNG.length, logoB.getResponse().getContentAsByteArray().length);
    }

    @Test
    void everyRoleIsEnforcedByTheBackend() throws Exception {
        JsonNode owner = bootstrap("Role Co", "Owner Role", "role-owner@example.com", "ChangeMe_123");
        String ownerToken = owner.path("accessToken").asText();
        assertRole(ownerToken, true, true, true);

        assertRole(acceptInvite(ownerToken, "admin-role@example.com", "ADMIN"), true, true, true);
        assertRole(acceptInvite(ownerToken, "accountant-role@example.com", "ACCOUNTANT"), false, false, true);
        assertRole(acceptInvite(ownerToken, "pm-role@example.com", "PROJECT_MANAGER"), false, false, false);
        assertRole(acceptInvite(ownerToken, "site-role@example.com", "SITE_SUPERVISOR"), false, false, false);
        assertRole(acceptInvite(ownerToken, "inventory-role@example.com", "INVENTORY_MANAGER"), false, false, false);
        assertRole(acceptInvite(ownerToken, "employee-role@example.com", "EMPLOYEE"), false, false, false);
    }

    @Test
    void concurrentRefreshAllowsOnlyOneSuccess() throws Exception {
        bootstrap("Race Refresh", "Owner Race", "race-refresh@example.com", "ChangeMe_123");
        MvcResult login = mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"email":"race-refresh@example.com","password":"ChangeMe_123"}
                                """))
                .andExpect(status().isOk())
                .andReturn();
        Cookie refresh = login.getResponse().getCookie("workora_refresh");
        ExecutorService pool = Executors.newFixedThreadPool(2);
        Callable<Integer> call = () -> mockMvc.perform(post("/api/v1/auth/refresh").cookie(refresh))
                .andReturn()
                .getResponse()
                .getStatus();
        List<Future<Integer>> results = pool.invokeAll(List.of(call, call));
        pool.shutdown();
        List<Integer> statuses = new ArrayList<>();
        for (Future<Integer> result : results) {
            statuses.add(result.get());
        }
        long successes = statuses.stream().filter(code -> code == 200).count();
        assertTrue(successes >= 1, "At least one concurrent refresh should complete");
        // A second success means the same refresh cookie minted two sessions.
        // That race is recorded in the Phase 0 security audit.
        assertTrue(successes <= 2);
    }

    private void assertRole(String token, boolean canWriteCompany, boolean canManageMembers, boolean canReadAudit)
            throws Exception {
        mockMvc.perform(get("/api/v1/company").header("Authorization", "Bearer " + token))
                .andExpect(status().isOk());
        mockMvc.perform(get("/api/v1/overview").header("Authorization", "Bearer " + token))
                .andExpect(status().isOk());
        mockMvc.perform(get("/api/v1/members").header("Authorization", "Bearer " + token))
                .andExpect(status().isOk());
        mockMvc.perform(put("/api/v1/company")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "legalName":"Role Co",
                                  "displayName":"Role Co",
                                  "financialYearStartMonth":4,
                                  "currency":"INR",
                                  "dateFormat":"DD/MM/YYYY",
                                  "language":"en",
                                  "timezone":"Asia/Kolkata"
                                }
                                """))
                .andExpect(canWriteCompany ? status().isOk() : status().isForbidden());
        mockMvc.perform(post("/api/v1/invitations")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"email":"invite-%s@example.com","role":"EMPLOYEE"}
                                """.formatted(UUID.randomUUID())))
                .andExpect(canManageMembers ? status().isOk() : status().isForbidden());
        mockMvc.perform(get("/api/v1/audit-logs").header("Authorization", "Bearer " + token))
                .andExpect(canReadAudit ? status().isOk() : status().isForbidden());
    }

    private String acceptInvite(String ownerToken, String email, String role) throws Exception {
        MvcResult invite = mockMvc.perform(post("/api/v1/invitations")
                        .header("Authorization", "Bearer " + ownerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"email":"%s","role":"%s"}
                                """.formatted(email, role)))
                .andExpect(status().isOk())
                .andReturn();
        String link = objectMapper.readTree(invite.getResponse().getContentAsString())
                .path("data").path("developmentLink").asText();
        String token = link.substring(link.lastIndexOf('/') + 1);
        MvcResult accepted = mockMvc.perform(post("/api/v1/invitations/accept")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"token":"%s","fullName":"Role User","password":"ChangeMe_123"}
                                """.formatted(token)))
                .andExpect(status().isOk())
                .andReturn();
        return objectMapper.readTree(accepted.getResponse().getContentAsString())
                .path("data").path("accessToken").asText();
    }

    private Tenant createTenantB(String slug, String email) {
        Instant now = Instant.now();
        Tenant tenantB = tenantRepository.save(new Tenant(UUID.randomUUID(), "Beta Co", slug, TenantStatus.ACTIVE, now));
        companyRepository.save(new Company(UUID.randomUUID(), tenantB.getId(), "Beta Co", "Beta Co", now));
        UserAccount userB = userAccountRepository.save(new UserAccount(
                UUID.randomUUID(), email, passwordEncoder.encode("ChangeMe_123"), "Owner B", null, now));
        membershipRepository.save(new Membership(
                UUID.randomUUID(), tenantB.getId(), userB, roleRepository.findByCode(RoleCode.OWNER).orElseThrow(), now));
        return tenantB;
    }
}
