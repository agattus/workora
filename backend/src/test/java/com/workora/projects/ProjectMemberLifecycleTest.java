package com.workora.projects;

import com.fasterxml.jackson.databind.JsonNode;
import com.workora.WorkoraIntegrationTest;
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
import org.springframework.security.crypto.password.PasswordEncoder;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class ProjectMemberLifecycleTest extends WorkoraIntegrationTest {

    @Autowired
    private TenantRepository tenantRepository;
    @Autowired
    private UserAccountRepository userAccountRepository;
    @Autowired
    private MembershipRepository membershipRepository;
    @Autowired
    private RoleRepository roleRepository;
    @Autowired
    private PasswordEncoder passwordEncoder;

    @Test
    void removingMemberEndsAssignmentsWithoutRestoringThemOnReAdd() throws Exception {
        JsonNode session = bootstrap("Lifecycle Co", "Asha Rao", "lifecycle-owner@example.com", "ChangeMe_123");
        String owner = token(session);
        UUID tenantId = UUID.fromString(session.path("user").path("tenantId").asText());
        Membership one = member(tenantId, "lifecycle-one@example.com", "One", RoleCode.SITE_SUPERVISOR);
        Membership two = member(tenantId, "lifecycle-two@example.com", "Two", RoleCode.SITE_SUPERVISOR);
        String supervisorToken = loginToken("lifecycle-one@example.com");
        String clientId = createClient(owner);
        String projectId = createProject(owner, clientId, "P-LIFE", "Lifecycle job");
        String otherProjectId = createProject(owner, clientId, "P-LIFE-2", "Other job");
        String siteA = createSite(owner, projectId, "Yard A", "YA-1");
        String siteB = createSite(owner, projectId, "Yard B", "YB-1");
        String otherSite = createSite(owner, otherProjectId, "Other yard", "OT-1");

        assignProject(owner, projectId, one.getId(), "SUPERVISOR");
        assignProject(owner, projectId, two.getId(), "SUPERVISOR");
        assignProject(owner, otherProjectId, one.getId(), "SUPERVISOR");
        JsonNode first = assignSite(owner, siteA, one.getId(), "SUPERVISOR");
        assignSite(owner, siteB, one.getId(), "MEMBER");
        assignSite(owner, siteA, two.getId(), "MEMBER");
        assignSite(owner, otherSite, one.getId(), "SUPERVISOR");
        String endedId = first.path("data").path("id").asText();

        LocalDate today = companyToday(tenantId);
        JsonNode draft = read(mockMvc.perform(post("/api/v1/sites/" + siteA + "/daily-reports")
                        .header("Authorization", "Bearer " + supervisorToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(reportBody(today, "Morning diary", 2, null)))
                .andExpect(status().isOk())
                .andReturn());

        mockMvc.perform(delete("/api/v1/projects/" + projectId + "/members/" + one.getId())
                        .header("Authorization", "Bearer " + owner))
                .andExpect(status().isOk());

        assertEquals(0, currentAssignments(siteA, one.getId()));
        assertEquals(0, currentAssignments(siteB, one.getId()));
        assertEquals(1, currentAssignments(siteA, two.getId()));
        assertEquals(1, currentAssignments(otherSite, one.getId()));
        assertEquals(0, projectMemberships(projectId, one.getId()));
        assertEquals(1, projectMemberships(projectId, two.getId()));
        assertEquals(1, projectMemberships(otherProjectId, one.getId()));

        JsonNode history = read(mockMvc.perform(get("/api/v1/sites/" + siteA + "/assignments?current=false")
                        .header("Authorization", "Bearer " + owner))
                .andExpect(status().isOk())
                .andReturn());
        assertTrue(history.path("data").findValuesAsText("id").contains(endedId));
        assertTrue(history.path("data").findValuesAsText("endReason").contains("REMOVED"));
        assertFalse(history.path("data").findValuesAsText("id").isEmpty());

        mockMvc.perform(post("/api/v1/daily-reports/" + draft.path("data").path("id").asText() + "/submit")
                        .header("Authorization", "Bearer " + supervisorToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"version":%s}
                                """.formatted(draft.path("data").path("version").asLong())))
                .andExpect(status().isNotFound());

        Integer removedAudits = jdbcTemplate.queryForObject(
                """
                select count(*) from audit_logs
                where action = 'PROJECT_MEMBER_REMOVED'
                  and details->>'membershipId' = ?
                  and (details->>'endedAssignmentCount')::int = 2
                """,
                Integer.class, one.getId().toString());
        assertEquals(1, removedAudits);
        Integer endedAudits = jdbcTemplate.queryForObject(
                """
                select count(*) from audit_logs
                where action = 'SITE_ASSIGNMENT_ENDED'
                  and details->>'endedBecause' = 'PROJECT_MEMBER_REMOVED'
                  and details->>'membershipId' = ?
                """,
                Integer.class, one.getId().toString());
        assertEquals(2, endedAudits);

        assignProject(owner, projectId, one.getId(), "SUPERVISOR");
        mockMvc.perform(get("/api/v1/sites/" + siteA + "/assignments?current=true")
                        .header("Authorization", "Bearer " + owner))
                .andExpect(jsonPath("$.data[?(@.membershipId == '%s')]".formatted(one.getId())).isEmpty());
        mockMvc.perform(get("/api/v1/sites/" + siteB + "/assignments?current=true")
                        .header("Authorization", "Bearer " + owner))
                .andExpect(jsonPath("$.data[?(@.membershipId == '%s')]".formatted(one.getId())).isEmpty());

        JsonNode reassigned = assignSite(owner, siteA, one.getId(), "SUPERVISOR");
        assertNotEquals(endedId, reassigned.path("data").path("id").asText());
        assertEquals(1, currentAssignments(siteA, one.getId()));
        mockMvc.perform(get("/api/v1/sites/" + siteA + "/assignments?current=false")
                        .header("Authorization", "Bearer " + owner))
                .andExpect(jsonPath("$.data.length()").value(3));

        mockMvc.perform(post("/api/v1/sites/" + siteA + "/daily-reports")
                        .header("Authorization", "Bearer " + supervisorToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(reportBody(today.minusDays(1), "After reassign", 1, null)))
                .andExpect(status().isOk());
    }

    @Test
    void crossTenantRemovalAndAssignmentAccessAreRejected() throws Exception {
        JsonNode session = bootstrap("Tenant Life", "Owner A", "life-a@example.com", "ChangeMe_123");
        String owner = token(session);
        UUID tenantId = UUID.fromString(session.path("user").path("tenantId").asText());
        Membership member = member(tenantId, "life-crew@example.com", "Crew", RoleCode.EMPLOYEE);
        String clientId = createClient(owner);
        String projectId = createProject(owner, clientId, "P-XA", "Alpha");
        String siteId = createSite(owner, projectId, "Alpha yard", "AX-1");
        assignProject(owner, projectId, member.getId(), "MEMBER");
        assignSite(owner, siteId, member.getId(), "MEMBER");

        String other = otherTenantToken("life-b@example.com");
        mockMvc.perform(delete("/api/v1/projects/" + projectId + "/members/" + member.getId())
                        .header("Authorization", "Bearer " + other))
                .andExpect(status().isNotFound());
        mockMvc.perform(get("/api/v1/sites/" + siteId + "/assignments")
                        .header("Authorization", "Bearer " + other))
                .andExpect(status().isNotFound());
        mockMvc.perform(post("/api/v1/sites/" + siteId + "/assignments")
                        .header("Authorization", "Bearer " + other)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(assignBody(member.getId(), "VIEWER")))
                .andExpect(status().isNotFound());
        assertEquals(1, currentAssignments(siteId, member.getId()));
        assertEquals(1, projectMemberships(projectId, member.getId()));
    }

    @Test
    void existingProjectSiteAndReportWorkflowsStillWork() throws Exception {
        JsonNode session = bootstrap("Still Works", "Asha Rao", "still-works@example.com", "ChangeMe_123");
        String owner = token(session);
        UUID tenantId = UUID.fromString(session.path("user").path("tenantId").asText());
        Membership crew = member(tenantId, "still-crew@example.com", "Crew", RoleCode.EMPLOYEE);
        String clientId = createClient(owner);
        String projectId = createProject(owner, clientId, "P-SW", "Still working");
        String siteId = createSite(owner, projectId, "Platform", "PL-1");
        assignSite(owner, siteId, crew.getId(), "MEMBER");
        mockMvc.perform(get("/api/v1/projects/" + projectId + "/members")
                        .header("Authorization", "Bearer " + owner))
                .andExpect(jsonPath("$.data[?(@.membershipId == '%s')]".formatted(crew.getId())).isNotEmpty());
        mockMvc.perform(post("/api/v1/sites/" + siteId + "/daily-reports")
                        .header("Authorization", "Bearer " + owner)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(reportBody(companyToday(tenantId), "Owner diary", 1, null)))
                .andExpect(status().isOk());
        mockMvc.perform(delete("/api/v1/projects/" + projectId + "/members/" + crew.getId())
                        .header("Authorization", "Bearer " + owner))
                .andExpect(status().isOk());
        mockMvc.perform(get("/api/v1/sites/" + siteId)
                        .header("Authorization", "Bearer " + owner))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.siteCode").value("PL-1"));
    }

    private int currentAssignments(String siteId, UUID membershipId) {
        Integer count = jdbcTemplate.queryForObject(
                "select count(*) from site_assignments where site_id = ?::uuid and membership_id = ?::uuid and ends_at is null",
                Integer.class, siteId, membershipId);
        return count == null ? 0 : count;
    }

    private int projectMemberships(String projectId, UUID membershipId) {
        Integer count = jdbcTemplate.queryForObject(
                "select count(*) from project_members where project_id = ?::uuid and membership_id = ?::uuid",
                Integer.class, projectId, membershipId);
        return count == null ? 0 : count;
    }

    private JsonNode assignSite(String token, String siteId, UUID membershipId, String role) throws Exception {
        return read(mockMvc.perform(post("/api/v1/sites/" + siteId + "/assignments")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(assignBody(membershipId, role)))
                .andExpect(status().isOk())
                .andReturn());
    }

    private void assignProject(String token, String projectId, UUID membershipId, String assignment) throws Exception {
        mockMvc.perform(post("/api/v1/projects/" + projectId + "/members")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"membershipId":"%s","assignment":"%s","primary":false}
                                """.formatted(membershipId, assignment)))
                .andExpect(status().isOk());
    }

    private String createSite(String token, String projectId, String name, String code) throws Exception {
        JsonNode created = read(mockMvc.perform(post("/api/v1/projects/" + projectId + "/sites")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"name":"%s","siteCode":"%s","status":"ACTIVE","city":"Pune","country":"India"}
                                """.formatted(name, code)))
                .andExpect(status().isOk())
                .andReturn());
        return created.path("data").path("id").asText();
    }

    private String createClient(String token) throws Exception {
        JsonNode created = read(mockMvc.perform(post("/api/v1/clients")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"displayName":"Lifecycle Client","status":"ACTIVE"}
                                """))
                .andExpect(status().isOk())
                .andReturn());
        return created.path("data").path("id").asText();
    }

    private String createProject(String token, String clientId, String number, String name) throws Exception {
        JsonNode created = read(mockMvc.perform(post("/api/v1/projects")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"projectNumber":"%s","name":"%s","clientId":"%s","status":"ACTIVE"}
                                """.formatted(number, name, clientId)))
                .andExpect(status().isOk())
                .andReturn());
        return created.path("data").path("id").asText();
    }

    private Membership member(UUID tenantId, String email, String name, RoleCode role) {
        Instant now = Instant.now();
        UserAccount user = userAccountRepository.save(new UserAccount(
                UUID.randomUUID(), email, passwordEncoder.encode("ChangeMe_123"), name, null, now));
        return membershipRepository.save(new Membership(
                UUID.randomUUID(), tenantId, user, roleRepository.findByCode(role).orElseThrow(), now));
    }

    private Tenant otherTenant(String email) {
        Instant now = Instant.now();
        Tenant tenant = tenantRepository.save(new Tenant(
                UUID.randomUUID(), "Other " + email, "other-" + Math.abs(email.hashCode()), TenantStatus.ACTIVE, now));
        UserAccount user = userAccountRepository.save(new UserAccount(
                UUID.randomUUID(), email, passwordEncoder.encode("ChangeMe_123"), "Other Owner", null, now));
        membershipRepository.save(new Membership(
                UUID.randomUUID(), tenant.getId(), user, roleRepository.findByCode(RoleCode.OWNER).orElseThrow(), now));
        return tenant;
    }

    private String otherTenantToken(String email) throws Exception {
        otherTenant(email);
        return loginToken(email);
    }

    private LocalDate companyToday(UUID tenantId) {
        String timezone = jdbcTemplate.queryForObject(
                "select timezone from companies where tenant_id = ?", String.class, tenantId);
        return LocalDate.now(ZoneId.of(timezone));
    }

    private String assignBody(UUID membershipId, String assignment) {
        return """
                {"membershipId":"%s","assignment":"%s"}
                """.formatted(membershipId, assignment);
    }

    private String reportBody(LocalDate date, String workDone, Integer labour, Long version) {
        String versionField = version == null ? "" : ",\"version\":" + version;
        String labourField = labour == null ? "" : ",\"labourCount\":" + labour;
        return """
                {"reportDate":"%s","workDone":"%s"%s%s}
                """.formatted(date, workDone, labourField, versionField);
    }

    private String token(JsonNode session) {
        return session.path("accessToken").asText();
    }

    private String loginToken(String email) throws Exception {
        return token(login(email, "ChangeMe_123"));
    }

    private JsonNode read(org.springframework.test.web.servlet.MvcResult result) throws Exception {
        return objectMapper.readTree(result.getResponse().getContentAsString());
    }
}
