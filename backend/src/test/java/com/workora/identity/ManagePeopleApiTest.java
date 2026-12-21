package com.workora.identity;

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
import com.workora.identity.service.MailDeliveryService;
import com.workora.tenant.Tenant;
import com.workora.tenant.TenantRepository;
import com.workora.tenant.TenantStatus;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.MvcResult;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class ManagePeopleApiTest extends WorkoraIntegrationTest {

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
    @Autowired
    private MailDeliveryService mailDeliveryService;

    @Test
    void existingAccountCannotAcceptInvitationWithoutAuthenticationOrPassword() throws Exception {
        JsonNode owner = bootstrap("Secure Co", "Owner S", "owner-secure@example.com", "ChangeMe_123");
        createExternalUser("existing@example.com", "Existing User", "ChangeMe_123");
        String token = invite(owner.path("accessToken").asText(), "existing@example.com", "EMPLOYEE");

        mockMvc.perform(post("/api/v1/invitations/accept")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"token":"%s"}
                                """.formatted(token)))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void existingAccountCanAcceptWithMatchingAuthentication() throws Exception {
        JsonNode owner = bootstrap("Auth Co", "Owner A", "owner-auth@example.com", "ChangeMe_123");
        createExternalUser("member-auth@example.com", "Member Auth", "ChangeMe_123");
        String inviteToken = invite(owner.path("accessToken").asText(), "member-auth@example.com", "EMPLOYEE");
        String memberToken = login("member-auth@example.com", "ChangeMe_123").path("accessToken").asText();

        mockMvc.perform(post("/api/v1/invitations/accept")
                        .header("Authorization", "Bearer " + memberToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"token":"%s"}
                                """.formatted(inviteToken)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.user.email").value("member-auth@example.com"));
    }

    @Test
    void existingAccountCanAcceptWithPasswordWhenSignedOut() throws Exception {
        JsonNode owner = bootstrap("Pass Co", "Owner P", "owner-pass@example.com", "ChangeMe_123");
        createExternalUser("member-pass@example.com", "Member Pass", "ChangeMe_123");
        String inviteToken = invite(owner.path("accessToken").asText(), "member-pass@example.com", "EMPLOYEE");

        mockMvc.perform(post("/api/v1/invitations/accept")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"token":"%s","password":"ChangeMe_123"}
                                """.formatted(inviteToken)))
                .andExpect(status().isOk());
    }

    @Test
    void mismatchedAuthenticatedEmailCannotAcceptInvitation() throws Exception {
        JsonNode owner = bootstrap("Mismatch Co", "Owner M", "owner-mismatch@example.com", "ChangeMe_123");
        createExternalUser("invited@example.com", "Invited", "ChangeMe_123");
        String inviteToken = invite(owner.path("accessToken").asText(), "invited@example.com", "EMPLOYEE");

        mockMvc.perform(post("/api/v1/invitations/accept")
                        .header("Authorization", "Bearer " + owner.path("accessToken").asText())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"token":"%s"}
                                """.formatted(inviteToken)))
                .andExpect(status().isForbidden());
    }

    @Test
    void invalidAndExpiredTokensAreRejected() throws Exception {
        JsonNode owner = bootstrap("Expire Co", "Owner E", "owner-expire@example.com", "ChangeMe_123");
        String token = invite(owner.path("accessToken").asText(), "late@example.com", "EMPLOYEE");

        mockMvc.perform(get("/api/v1/invitations/preview").param("token", "not-a-real-token"))
                .andExpect(status().isBadRequest());

        jdbcTemplate.update("update invitations set expires_at = now() - interval '1 hour' where email = 'late@example.com'");
        mockMvc.perform(post("/api/v1/invitations/accept")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"token":"%s","fullName":"Late User","password":"ChangeMe_123"}
                                """.formatted(token)))
                .andExpect(status().isBadRequest());

        mockMvc.perform(get("/api/v1/invitations").header("Authorization", "Bearer " + owner.path("accessToken").asText()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data[0].status").value("EXPIRED"));
    }

    @Test
    void reusedInvitationTokenIsRejected() throws Exception {
        JsonNode owner = bootstrap("Reuse Co", "Owner R", "owner-reuse@example.com", "ChangeMe_123");
        String token = invite(owner.path("accessToken").asText(), "reuse@example.com", "EMPLOYEE");
        mockMvc.perform(post("/api/v1/invitations/accept")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"token":"%s","fullName":"Reuse User","password":"ChangeMe_123"}
                                """.formatted(token)))
                .andExpect(status().isOk());
        mockMvc.perform(post("/api/v1/invitations/accept")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"token":"%s","fullName":"Reuse User","password":"ChangeMe_123"}
                                """.formatted(token)))
                .andExpect(status().isBadRequest());
    }

    @Test
    void concurrentInvitationAcceptanceAllowsOnlyOneSuccess() throws Exception {
        JsonNode owner = bootstrap("Race Co", "Owner C", "owner-race@example.com", "ChangeMe_123");
        createExternalUser("race@example.com", "Race User", "ChangeMe_123");
        String token = invite(owner.path("accessToken").asText(), "race@example.com", "EMPLOYEE");

        ExecutorService pool = Executors.newFixedThreadPool(2);
        Callable<Integer> accept = () -> mockMvc.perform(post("/api/v1/invitations/accept")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"token":"%s","password":"ChangeMe_123"}
                                """.formatted(token)))
                .andReturn()
                .getResponse()
                .getStatus();
        List<Future<Integer>> results = pool.invokeAll(List.of(accept, accept));
        pool.shutdown();
        List<Integer> statuses = new ArrayList<>();
        for (Future<Integer> result : results) {
            statuses.add(result.get());
        }
        assertEquals(1, statuses.stream().filter(code -> code == 200).count());
        assertTrue(statuses.stream().anyMatch(code -> code != 200));
    }

    @Test
    void resendInvalidatesPreviousToken() throws Exception {
        JsonNode owner = bootstrap("Resend Co", "Owner N", "owner-resend@example.com", "ChangeMe_123");
        MvcResult created = mockMvc.perform(post("/api/v1/invitations")
                        .header("Authorization", "Bearer " + owner.path("accessToken").asText())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"email":"resend@example.com","role":"EMPLOYEE"}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.invitedByName").value("Owner N"))
                .andExpect(jsonPath("$.data.deliveryStatus").value("OUTBOX"))
                .andReturn();
        JsonNode invitation = objectMapper.readTree(created.getResponse().getContentAsString()).path("data");
        String oldToken = tokenFrom(invitation.path("developmentLink").asText());

        MvcResult resent = mockMvc.perform(post("/api/v1/invitations/" + invitation.path("id").asText() + "/resend")
                        .header("Authorization", "Bearer " + owner.path("accessToken").asText()))
                .andExpect(status().isOk())
                .andReturn();
        String newToken = tokenFrom(objectMapper.readTree(resent.getResponse().getContentAsString())
                .path("data").path("developmentLink").asText());

        mockMvc.perform(get("/api/v1/invitations/preview").param("token", oldToken))
                .andExpect(status().isBadRequest());
        mockMvc.perform(get("/api/v1/invitations/preview").param("token", newToken))
                .andExpect(status().isOk());
        assertEquals(1, jdbcTemplate.queryForObject("select count(*) from invitations", Integer.class));
    }

    @Test
    void revokedInvitationCannotBeAccepted() throws Exception {
        JsonNode owner = bootstrap("Revoke Co", "Owner V", "owner-revoke@example.com", "ChangeMe_123");
        MvcResult created = mockMvc.perform(post("/api/v1/invitations")
                        .header("Authorization", "Bearer " + owner.path("accessToken").asText())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"email":"revoke@example.com","role":"EMPLOYEE"}
                                """))
                .andExpect(status().isOk())
                .andReturn();
        JsonNode invitation = objectMapper.readTree(created.getResponse().getContentAsString()).path("data");
        mockMvc.perform(post("/api/v1/invitations/" + invitation.path("id").asText() + "/revoke")
                        .header("Authorization", "Bearer " + owner.path("accessToken").asText()))
                .andExpect(status().isOk());
        mockMvc.perform(post("/api/v1/invitations/accept")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"token":"%s","fullName":"Revoked","password":"ChangeMe_123"}
                                """.formatted(tokenFrom(invitation.path("developmentLink").asText()))))
                .andExpect(status().isBadRequest());
    }

    @Test
    void lastOwnerCannotBeDemotedOrDeactivated() throws Exception {
        JsonNode owner = bootstrap("Owner Co", "Owner L", "owner-last@example.com", "ChangeMe_123");
        String token = owner.path("accessToken").asText();
        String membershipId = owner.path("user").path("membershipId").asText();

        mockMvc.perform(patch("/api/v1/members/" + membershipId)
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"role":"ADMIN"}
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.code").value("LAST_OWNER"));

        mockMvc.perform(patch("/api/v1/members/" + membershipId)
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"status":"DEACTIVATED"}
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.code").value("SELF_STATUS"));

        acceptNewRole(token, "second-owner@example.com", "OWNER");
        MvcResult listed = mockMvc.perform(get("/api/v1/members")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andReturn();
        JsonNode members = objectMapper.readTree(listed.getResponse().getContentAsString());
        String secondMembershipId = null;
        for (JsonNode member : members.path("data")) {
            if ("second-owner@example.com".equals(member.path("email").asText())) {
                secondMembershipId = member.path("membershipId").asText();
            }
        }
        mockMvc.perform(patch("/api/v1/members/" + secondMembershipId)
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"status":"DEACTIVATED"}
                                """))
                .andExpect(status().isOk());
        mockMvc.perform(patch("/api/v1/members/" + membershipId)
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"role":"ADMIN"}
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.code").value("LAST_OWNER"));
    }

    @Test
    void crossTenantInvitationAndMemberChangesAreRejected() throws Exception {
        JsonNode tenantA = bootstrap("Alpha People", "Owner A", "ownera-people@example.com", "ChangeMe_123");
        String tokenA = tenantA.path("accessToken").asText();
        Instant now = Instant.now();
        Tenant tenantB = tenantRepository.save(new Tenant(UUID.randomUUID(), "Beta People", "beta-people", TenantStatus.ACTIVE, now));
        companyRepository.save(new Company(UUID.randomUUID(), tenantB.getId(), "Beta People", "Beta People", now));
        UserAccount userB = userAccountRepository.save(new UserAccount(
                UUID.randomUUID(), "ownerb-people@example.com", passwordEncoder.encode("ChangeMe_123"), "Owner B", null, now));
        Membership membershipB = membershipRepository.save(new Membership(
                UUID.randomUUID(), tenantB.getId(), userB, roleRepository.findByCode(RoleCode.OWNER).orElseThrow(), now));
        UUID invitationB = UUID.randomUUID();
        jdbcTemplate.update("""
                insert into invitations (id, tenant_id, email, role_id, token_hash, invited_by, invited_by_name, status,
                    expires_at, created_at, updated_at, delivery_status, delivery_attempts, version)
                values (?, ?, 'other@example.com', ?, 'abc', ?, 'Owner B', 'PENDING', now() + interval '1 day', now(), now(), 'OUTBOX', 1, 0)
                """, invitationB, tenantB.getId(), roleRepository.findByCode(RoleCode.EMPLOYEE).orElseThrow().getId(), userB.getId());

        mockMvc.perform(post("/api/v1/invitations/" + invitationB + "/revoke")
                        .header("Authorization", "Bearer " + tokenA))
                .andExpect(status().isNotFound());
        mockMvc.perform(post("/api/v1/invitations/" + invitationB + "/resend")
                        .header("Authorization", "Bearer " + tokenA))
                .andExpect(status().isNotFound());
        mockMvc.perform(patch("/api/v1/members/" + membershipB.getId())
                        .header("Authorization", "Bearer " + tokenA)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"role":"EMPLOYEE"}
                                """))
                .andExpect(status().isNotFound());
    }

    @Test
    void emailDeliveryFailureCanBeRetriedWithoutDuplicatingInvitation() throws Exception {
        JsonNode owner = bootstrap("Mail Co", "Owner Mail", "owner-mail@example.com", "ChangeMe_123");
        mockMvc.perform(post("/api/v1/invitations")
                        .header("Authorization", "Bearer " + owner.path("accessToken").asText())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"email":"mail@example.com","role":"EMPLOYEE"}
                                """))
                .andExpect(status().isOk());
        jdbcTemplate.update("update mail_messages set status = 'FAILED', attempts = 1, last_error = 'temporary'");
        jdbcTemplate.update("update invitations set delivery_status = 'FAILED', delivery_attempts = 1");
        mailDeliveryService.retryFailed();
        assertEquals(1, jdbcTemplate.queryForObject("select count(*) from invitations", Integer.class));
        assertEquals("OUTBOX", jdbcTemplate.queryForObject("select status from mail_messages", String.class));
        assertEquals("OUTBOX", jdbcTemplate.queryForObject("select delivery_status from invitations", String.class));
    }

    @Test
    void employeesCannotManagePeople() throws Exception {
        JsonNode owner = bootstrap("Perm People", "Owner Perm", "owner-perm-people@example.com", "ChangeMe_123");
        String employeeToken = acceptNew(owner.path("accessToken").asText(), "employee-perm@example.com");
        mockMvc.perform(post("/api/v1/invitations")
                        .header("Authorization", "Bearer " + employeeToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"email":"nope@example.com","role":"EMPLOYEE"}
                                """))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/v1/invitations").header("Authorization", "Bearer " + employeeToken))
                .andExpect(status().isForbidden());
        mockMvc.perform(patch("/api/v1/members/" + owner.path("user").path("membershipId").asText())
                        .header("Authorization", "Bearer " + employeeToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"role":"EMPLOYEE"}
                                """))
                .andExpect(status().isForbidden());
    }

    @Test
    void memberSearchAndPaginationAreTenantScoped() throws Exception {
        JsonNode owner = bootstrap("Page Co", "Owner Page", "owner-page@example.com", "ChangeMe_123");
        acceptNew(owner.path("accessToken").asText(), "searchable@example.com");
        mockMvc.perform(get("/api/v1/members").param("q", "searchable").param("page", "0").param("size", "1")
                        .header("Authorization", "Bearer " + owner.path("accessToken").asText()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.length()").value(1))
                .andExpect(jsonPath("$.data[0].email").value("searchable@example.com"))
                .andExpect(jsonPath("$.meta.totalElements").value(1));
    }

    private String invite(String ownerToken, String email, String role) throws Exception {
        MvcResult result = mockMvc.perform(post("/api/v1/invitations")
                        .header("Authorization", "Bearer " + ownerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"email":"%s","role":"%s"}
                                """.formatted(email, role)))
                .andExpect(status().isOk())
                .andReturn();
        return tokenFrom(objectMapper.readTree(result.getResponse().getContentAsString())
                .path("data").path("developmentLink").asText());
    }

    private String acceptNew(String ownerToken, String email) throws Exception {
        return acceptNewRole(ownerToken, email, "EMPLOYEE");
    }

    private String acceptNewRole(String ownerToken, String email, String role) throws Exception {
        String token = invite(ownerToken, email, role);
        MvcResult accepted = mockMvc.perform(post("/api/v1/invitations/accept")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"token":"%s","fullName":"New Member","password":"ChangeMe_123"}
                                """.formatted(token)))
                .andExpect(status().isOk())
                .andReturn();
        return objectMapper.readTree(accepted.getResponse().getContentAsString()).path("data").path("accessToken").asText();
    }

    private void createExternalUser(String email, String name, String password) {
        Instant now = Instant.now();
        Tenant tenant = tenantRepository.save(new Tenant(UUID.randomUUID(), name + " Co", email.replace("@", "-"), TenantStatus.ACTIVE, now));
        companyRepository.save(new Company(UUID.randomUUID(), tenant.getId(), name + " Co", name + " Co", now));
        UserAccount user = userAccountRepository.save(new UserAccount(
                UUID.randomUUID(), email, passwordEncoder.encode(password), name, null, now));
        membershipRepository.save(new Membership(
                UUID.randomUUID(), tenant.getId(), user, roleRepository.findByCode(RoleCode.OWNER).orElseThrow(), now));
    }

    private String tokenFrom(String link) {
        return link.substring(link.lastIndexOf('/') + 1);
    }
}
