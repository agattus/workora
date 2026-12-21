package com.workora.sites;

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
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class SiteApiTest extends WorkoraIntegrationTest {

    private static final byte[] PDF = "%PDF-1.4 site".getBytes(StandardCharsets.US_ASCII);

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
    void ownerCreatesSitesAndKeepsAssignmentHistory() throws Exception {
        JsonNode ownerSession = bootstrap("Site Co", "Asha Rao", "sites-owner@example.com", "ChangeMe_123");
        String owner = token(ownerSession);
        UUID tenantId = UUID.fromString(ownerSession.path("user").path("tenantId").asText());
        Membership supervisor = member(tenantId, "site-supervisor@example.com", "Site Supervisor", RoleCode.SITE_SUPERVISOR);
        String projectId = createProject(owner, createClient(owner, "Site Client"), "P-SITE", "Depot");

        JsonNode created = read(mockMvc.perform(post("/api/v1/projects/" + projectId + "/sites")
                        .header("Authorization", "Bearer " + owner)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(siteBody("Yard A", "YA-1", "PLANNED", null)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.siteCode").value("YA-1"))
                .andExpect(jsonPath("$.data.projectNumber").value("P-SITE"))
                .andReturn());
        String siteId = created.path("data").path("id").asText();
        mockMvc.perform(post("/api/v1/projects/" + projectId + "/sites")
                        .header("Authorization", "Bearer " + owner)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(siteBody("Yard B", "YA-2", "ACTIVE", null)))
                .andExpect(status().isOk());
        mockMvc.perform(post("/api/v1/projects/" + projectId + "/sites")
                        .header("Authorization", "Bearer " + owner)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(siteBody("Yard Dup", "ya-1", "ACTIVE", null)))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.error.code").value("DUPLICATE_SITE_CODE"));

        mockMvc.perform(patch("/api/v1/sites/" + siteId)
                        .header("Authorization", "Bearer " + owner)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(siteBody("Yard A", "YA-1", "ACTIVE", 99L)))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.error.code").value("STALE_VERSION"));

        long version = created.path("data").path("version").asLong();
        mockMvc.perform(patch("/api/v1/sites/" + siteId)
                        .header("Authorization", "Bearer " + owner)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(siteBody("Yard A North", "YA-1", "ACTIVE", version)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.name").value("Yard A North"));

        JsonNode assigned = read(mockMvc.perform(post("/api/v1/sites/" + siteId + "/assignments")
                        .header("Authorization", "Bearer " + owner)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"membershipId":"%s","assignment":"SUPERVISOR","note":"Lead yard"}
                                """.formatted(supervisor.getId())))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.assignment").value("SUPERVISOR"))
                .andExpect(jsonPath("$.data.current").value(true))
                .andReturn());
        mockMvc.perform(get("/api/v1/projects/" + projectId + "/members")
                        .header("Authorization", "Bearer " + owner))
                .andExpect(jsonPath("$.data[?(@.membershipId == '%s')].assignment".formatted(supervisor.getId()))
                        .value("SUPERVISOR"));
        Integer projectGrants = jdbcTemplate.queryForObject(
                "select count(*) from audit_logs where action = 'PROJECT_MEMBER_ASSIGNED' and details->>'grantedBecause' = 'SITE_ASSIGNMENT'",
                Integer.class);
        assertEquals(1, projectGrants);

        mockMvc.perform(post("/api/v1/sites/" + siteId + "/assignments")
                        .header("Authorization", "Bearer " + owner)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"membershipId":"%s","assignment":"MEMBER"}
                                """.formatted(supervisor.getId())))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.assignment").value("MEMBER"))
                .andExpect(jsonPath("$.data.current").value(true));
        mockMvc.perform(get("/api/v1/sites/" + siteId + "/assignments?current=true")
                        .header("Authorization", "Bearer " + owner))
                .andExpect(jsonPath("$.data.length()").value(1))
                .andExpect(jsonPath("$.data[0].assignment").value("MEMBER"));
        JsonNode history = read(mockMvc.perform(get("/api/v1/sites/" + siteId + "/assignments?current=false")
                        .header("Authorization", "Bearer " + owner))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.length()").value(2))
                .andReturn());
        assertTrue(history.path("data").findValuesAsText("endReason").contains("ROLE_CHANGED"));
        String projectRole = jdbcTemplate.queryForObject(
                "select assignment from project_members where membership_id = ?",
                String.class, supervisor.getId());
        assertEquals("SUPERVISOR", projectRole);

        String currentId = assigned.path("data").path("id").asText();
        mockMvc.perform(post("/api/v1/sites/" + siteId + "/assignments/" + currentId + "/end")
                        .header("Authorization", "Bearer " + owner)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.error.code").value("ASSIGNMENT_NOT_CURRENT"));
        String liveId = history.path("data").get(0).path("id").asText();
        mockMvc.perform(post("/api/v1/sites/" + siteId + "/assignments/" + liveId + "/end")
                        .header("Authorization", "Bearer " + owner)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isOk());
        mockMvc.perform(get("/api/v1/sites/" + siteId + "/assignments?current=true")
                        .header("Authorization", "Bearer " + owner))
                .andExpect(jsonPath("$.data.length()").value(0));
        mockMvc.perform(get("/api/v1/sites/" + siteId + "/assignments?current=false")
                        .header("Authorization", "Bearer " + owner))
                .andExpect(jsonPath("$.data.length()").value(2));
    }

    @Test
    void closingASiteEndsAssignmentsAndHoldDoesNot() throws Exception {
        String owner = token(bootstrap("Close Co", "Owner C", "close-sites@example.com", "ChangeMe_123"));
        UUID tenantId = UUID.fromString(login("close-sites@example.com", "ChangeMe_123").path("user").path("tenantId").asText());
        Membership member = member(tenantId, "close-member@example.com", "Closer", RoleCode.EMPLOYEE);
        String projectId = createProject(owner, createClient(owner, "Close Client"), "P-CLOSE", "Closing job");
        JsonNode created = read(mockMvc.perform(post("/api/v1/projects/" + projectId + "/sites")
                        .header("Authorization", "Bearer " + owner)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(siteBody("Track", "TR-1", "ACTIVE", null)))
                .andExpect(status().isOk())
                .andReturn());
        String siteId = created.path("data").path("id").asText();
        mockMvc.perform(post("/api/v1/sites/" + siteId + "/assignments")
                        .header("Authorization", "Bearer " + owner)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"membershipId":"%s","assignment":"MEMBER"}
                                """.formatted(member.getId())))
                .andExpect(status().isOk());

        long version = created.path("data").path("version").asLong() + 0;
        JsonNode held = read(mockMvc.perform(patch("/api/v1/sites/" + siteId)
                        .header("Authorization", "Bearer " + owner)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(siteBody("Track", "TR-1", "ON_HOLD", version)))
                .andExpect(status().isOk())
                .andReturn());
        mockMvc.perform(get("/api/v1/sites/" + siteId + "/assignments?current=true")
                        .header("Authorization", "Bearer " + owner))
                .andExpect(jsonPath("$.data.length()").value(1));

        mockMvc.perform(patch("/api/v1/sites/" + siteId)
                        .header("Authorization", "Bearer " + owner)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(siteBody("Track", "TR-1", "COMPLETED", held.path("data").path("version").asLong())))
                .andExpect(status().isOk());
        mockMvc.perform(get("/api/v1/sites/" + siteId + "/assignments?current=true")
                        .header("Authorization", "Bearer " + owner))
                .andExpect(jsonPath("$.data.length()").value(0));
        mockMvc.perform(get("/api/v1/sites/" + siteId + "/assignments?current=false")
                        .header("Authorization", "Bearer " + owner))
                .andExpect(jsonPath("$.data[0].endReason").value("SITE_CLOSED"));
        mockMvc.perform(post("/api/v1/sites/" + siteId + "/assignments")
                        .header("Authorization", "Bearer " + owner)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"membershipId":"%s","assignment":"VIEWER"}
                                """.formatted(member.getId())))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.error.code").value("SITE_CLOSED"));
    }

    @Test
    void projectAccessAndRolesGateSiteAndDocumentEndpoints() throws Exception {
        JsonNode ownerSession = bootstrap("Gate Co", "Owner G", "gate-sites@example.com", "ChangeMe_123");
        String owner = token(ownerSession);
        UUID tenantId = UUID.fromString(ownerSession.path("user").path("tenantId").asText());
        Membership manager = member(tenantId, "gate-pm@example.com", "Pat Manager", RoleCode.PROJECT_MANAGER);
        Membership supervisor = member(tenantId, "gate-ss@example.com", "Sue Supervisor", RoleCode.SITE_SUPERVISOR);
        Membership accountant = member(tenantId, "gate-acc@example.com", "Ann Accountant", RoleCode.ACCOUNTANT);
        Membership employee = member(tenantId, "gate-emp@example.com", "Eli Employee", RoleCode.EMPLOYEE);
        String managerToken = loginToken("gate-pm@example.com");
        String supervisorToken = loginToken("gate-ss@example.com");
        String accountantToken = loginToken("gate-acc@example.com");
        String employeeToken = loginToken("gate-emp@example.com");
        String projectId = createProject(owner, createClient(owner, "Gate Client"), "P-GATE", "Gated job");
        JsonNode created = read(mockMvc.perform(post("/api/v1/projects/" + projectId + "/sites")
                        .header("Authorization", "Bearer " + owner)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(siteBody("Platform", "PL-1", "ACTIVE", null)))
                .andExpect(status().isOk())
                .andReturn());
        String siteId = created.path("data").path("id").asText();

        mockMvc.perform(get("/api/v1/auth/me").header("Authorization", "Bearer " + managerToken))
                .andExpect(jsonPath("$.data.permissions[?(@ == 'sites:read')]").exists())
                .andExpect(jsonPath("$.data.permissions[?(@ == 'sites:create')]").exists())
                .andExpect(jsonPath("$.data.permissions[?(@ == 'sites:assign')]").exists());
        mockMvc.perform(get("/api/v1/sites/" + siteId).header("Authorization", "Bearer " + managerToken))
                .andExpect(status().isNotFound());
        mockMvc.perform(get("/api/v1/sites/" + siteId + "/assignments").header("Authorization", "Bearer " + managerToken))
                .andExpect(status().isNotFound());
        mockMvc.perform(get("/api/v1/projects/" + projectId + "/sites").header("Authorization", "Bearer " + supervisorToken))
                .andExpect(status().isNotFound());
        mockMvc.perform(get("/api/v1/sites").header("Authorization", "Bearer " + employeeToken))
                .andExpect(status().isForbidden());

        assignProject(owner, projectId, manager.getId(), "MANAGER");
        assignProject(owner, projectId, supervisor.getId(), "SUPERVISOR");
        assignProject(owner, projectId, accountant.getId(), "VIEWER");

        mockMvc.perform(get("/api/v1/sites/" + siteId).header("Authorization", "Bearer " + managerToken))
                .andExpect(status().isOk());
        mockMvc.perform(get("/api/v1/projects/" + projectId + "/sites").header("Authorization", "Bearer " + supervisorToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.length()").value(1));
        mockMvc.perform(post("/api/v1/projects/" + projectId + "/sites")
                        .header("Authorization", "Bearer " + supervisorToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(siteBody("Nope", "NO-1", "ACTIVE", null)))
                .andExpect(status().isForbidden());
        mockMvc.perform(post("/api/v1/sites/" + siteId + "/assignments")
                        .header("Authorization", "Bearer " + supervisorToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"membershipId":"%s","assignment":"MEMBER"}
                                """.formatted(employee.getId())))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/v1/sites/" + siteId).header("Authorization", "Bearer " + accountantToken))
                .andExpect(status().isOk());
        mockMvc.perform(patch("/api/v1/sites/" + siteId)
                        .header("Authorization", "Bearer " + accountantToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(siteBody("Platform", "PL-1", "ACTIVE", 0L)))
                .andExpect(status().isForbidden());

        mockMvc.perform(multipart("/api/v1/documents")
                        .file(new MockMultipartFile("file", "site.pdf", "application/pdf", PDF))
                        .param("entityType", "SITE")
                        .param("entityId", siteId)
                        .header("Authorization", "Bearer " + managerToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.entityType").value("SITE"));
        mockMvc.perform(get("/api/v1/documents?entityType=SITE&entityId=" + siteId)
                        .header("Authorization", "Bearer " + supervisorToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.length()").value(1));
        mockMvc.perform(get("/api/v1/documents/" + read(mockMvc.perform(get("/api/v1/documents?entityType=SITE&entityId=" + siteId)
                        .header("Authorization", "Bearer " + managerToken)).andReturn()).path("data").get(0).path("id").asText()
                        + "/download")
                        .header("Authorization", "Bearer " + managerToken))
                .andExpect(status().isOk())
                .andExpect(content().bytes(PDF));
        mockMvc.perform(multipart("/api/v1/documents")
                        .file(new MockMultipartFile("file", "report.pdf", "application/pdf", PDF))
                        .param("entityType", "SITE_REPORT")
                        .param("entityId", siteId)
                        .header("Authorization", "Bearer " + owner))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.code").value("ENTITY_TYPE_UNAVAILABLE"));

        String other = otherTenantToken("gate-other@example.com");
        mockMvc.perform(get("/api/v1/sites/" + siteId).header("Authorization", "Bearer " + other))
                .andExpect(status().isNotFound());
        mockMvc.perform(get("/api/v1/sites/" + siteId + "/assignments").header("Authorization", "Bearer " + other))
                .andExpect(status().isNotFound());
        mockMvc.perform(multipart("/api/v1/documents")
                        .file(new MockMultipartFile("file", "steal.pdf", "application/pdf", PDF))
                        .param("entityType", "SITE")
                        .param("entityId", siteId)
                        .header("Authorization", "Bearer " + other))
                .andExpect(status().isNotFound());

        Membership outsider = member(otherTenant("foreign-site@example.com").getId(),
                "foreign-site-emp@example.com", "Outsider", RoleCode.EMPLOYEE);
        mockMvc.perform(post("/api/v1/sites/" + siteId + "/assignments")
                        .header("Authorization", "Bearer " + owner)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"membershipId":"%s","assignment":"VIEWER"}
                                """.formatted(outsider.getId())))
                .andExpect(status().isNotFound());
    }

    @Test
    void cancelledProjectRejectsNewSitesAndCoordinatesMustBePaired() throws Exception {
        String owner = token(bootstrap("Closed Proj", "Owner P", "closed-proj@example.com", "ChangeMe_123"));
        String clientId = createClient(owner, "Closed Client");
        JsonNode project = read(mockMvc.perform(post("/api/v1/projects")
                        .header("Authorization", "Bearer " + owner)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"projectNumber":"P-CAN","name":"Cancelled job","clientId":"%s","status":"CANCELLED"}
                                """.formatted(clientId)))
                .andExpect(status().isOk())
                .andReturn());
        String projectId = project.path("data").path("id").asText();
        mockMvc.perform(post("/api/v1/projects/" + projectId + "/sites")
                        .header("Authorization", "Bearer " + owner)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(siteBody("Gone", "GN-1", "ACTIVE", null)))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.error.code").value("PROJECT_NOT_OPEN"));

        String openId = createProject(owner, clientId, "P-OPEN", "Open job");
        mockMvc.perform(post("/api/v1/projects/" + openId + "/sites")
                        .header("Authorization", "Bearer " + owner)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"name":"Bad geo","siteCode":"GEO-1","status":"ACTIVE","latitude":18.5,"startDate":"2026-02-01","expectedCompletionDate":"2026-01-01"}
                                """))
                .andExpect(status().isBadRequest());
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

    private String siteBody(String name, String code, String status, Long version) {
        String versionField = version == null ? "" : ",\"version\":" + version;
        return """
                {"name":"%s","siteCode":"%s","description":"Platform work","city":"Pune","country":"India","locationLabel":"km 12","status":"%s","startDate":"2026-01-01","expectedCompletionDate":"2026-12-31"%s}
                """.formatted(name, code, status, versionField);
    }

    private String createClient(String token, String name) throws Exception {
        JsonNode created = read(mockMvc.perform(post("/api/v1/clients")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"displayName":"%s","status":"ACTIVE"}
                                """.formatted(name)))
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
        Tenant tenant = tenantRepository.save(new Tenant(UUID.randomUUID(), "Other " + email, "other-" + Math.abs(email.hashCode()), TenantStatus.ACTIVE, now));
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
