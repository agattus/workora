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
import org.springframework.dao.DataAccessException;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.time.Instant;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class ProjectContractApiTest extends WorkoraIntegrationTest {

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
    void ownerManagesClientsProjectsAndContractRevisions() throws Exception {
        String owner = token(bootstrap("Northline", "Asha Rao", "asha-projects@example.com", "ChangeMe_123"));
        String clientId = createClient(owner, "Harbor Civic");
        mockMvc.perform(get("/api/v1/clients?q=harbor")
                        .header("Authorization", "Bearer " + owner))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data[0].displayName").value("Harbor Civic"))
                .andExpect(jsonPath("$.data[0].billingCity").value("Pune"));

        String projectId = createProject(owner, clientId, "P-100", "Civic depot");
        mockMvc.perform(get("/api/v1/projects/" + projectId).header("Authorization", "Bearer " + owner))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.clientName").value("Harbor Civic"))
                .andExpect(jsonPath("$.data.originalValue").doesNotExist());

        String contractId = createContract(owner, projectId, "C-100", "ACTIVE");
        mockMvc.perform(patch("/api/v1/contracts/" + contractId)
                        .header("Authorization", "Bearer " + owner)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(contractBody(projectId, "C-100", "250000.00", "ACTIVE", 0)))
                .andExpect(status().isConflict());

        JsonNode revision = read(mockMvc.perform(post("/api/v1/contracts/" + contractId + "/revisions")
                        .header("Authorization", "Bearer " + owner))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.revisionNumber").value(2))
                .andExpect(jsonPath("$.data.status").value("DRAFT"))
                .andExpect(jsonPath("$.data.revisedValue").value("100000.00"))
                .andReturn());
        String revisionId = revision.path("data").path("id").asText();
        mockMvc.perform(patch("/api/v1/contracts/" + revisionId)
                        .header("Authorization", "Bearer " + owner)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(contractBody(projectId, "C-100", "125000.50", "ACTIVE", 0)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.originalValue").value("125000.50"))
                .andExpect(jsonPath("$.data.revisedValue").value("125000.50"));
        mockMvc.perform(get("/api/v1/contracts/" + contractId).header("Authorization", "Bearer " + owner))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("SUPERSEDED"))
                .andExpect(jsonPath("$.data.originalValue").value("100000.00"));
    }

    @Test
    void projectAssignmentAndRolesLimitOperationalAccess() throws Exception {
        JsonNode ownerSession = bootstrap("Access Co", "Owner A", "access-owner@example.com", "ChangeMe_123");
        String owner = token(ownerSession);
        UUID tenantId = UUID.fromString(ownerSession.path("user").path("tenantId").asText());
        Membership employee = member(tenantId, "employee-access@example.com", "Employee One", RoleCode.EMPLOYEE);
        Membership supervisor = member(tenantId, "supervisor-access@example.com", "Supervisor One", RoleCode.SITE_SUPERVISOR);
        Membership manager = member(tenantId, "manager-access@example.com", "Manager One", RoleCode.PROJECT_MANAGER);
        String employeeToken = loginToken("employee-access@example.com");
        String supervisorToken = loginToken("supervisor-access@example.com");
        String managerToken = loginToken("manager-access@example.com");

        mockMvc.perform(get("/api/v1/auth/me").header("Authorization", "Bearer " + employeeToken))
                .andExpect(jsonPath("$.data.permissions[?(@ == 'projects:write')]").doesNotExist())
                .andExpect(jsonPath("$.data.permissions[?(@ == 'contracts:read')]").doesNotExist())
                .andExpect(jsonPath("$.data.permissions[?(@ == 'sites:read')]").doesNotExist());
        mockMvc.perform(get("/api/v1/auth/me").header("Authorization", "Bearer " + supervisorToken))
                .andExpect(jsonPath("$.data.permissions[?(@ == 'sites:read')]").exists())
                .andExpect(jsonPath("$.data.permissions[?(@ == 'projects:write')]").doesNotExist())
                .andExpect(jsonPath("$.data.permissions[?(@ == 'contracts:read')]").doesNotExist());
        mockMvc.perform(get("/api/v1/auth/me").header("Authorization", "Bearer " + managerToken))
                .andExpect(jsonPath("$.data.permissions[?(@ == 'projects:write')]").exists())
                .andExpect(jsonPath("$.data.permissions[?(@ == 'contracts:write')]").exists());

        String clientId = createClient(owner, "Assigned Client");
        String projectId = createProject(owner, clientId, "P-200", "Restricted job");
        mockMvc.perform(get("/api/v1/projects/" + projectId).header("Authorization", "Bearer " + employeeToken))
                .andExpect(status().isNotFound());
        mockMvc.perform(get("/api/v1/projects/" + projectId).header("Authorization", "Bearer " + managerToken))
                .andExpect(status().isNotFound());
        mockMvc.perform(post("/api/v1/projects")
                        .header("Authorization", "Bearer " + employeeToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(projectBody(clientId, "P-201", "Nope")))
                .andExpect(status().isForbidden());

        mockMvc.perform(post("/api/v1/projects/" + projectId + "/members")
                        .header("Authorization", "Bearer " + owner)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"membershipId":"%s","assignment":"MEMBER","primary":false}
                                """.formatted(employee.getId())))
                .andExpect(status().isOk());
        mockMvc.perform(post("/api/v1/projects/" + projectId + "/members")
                        .header("Authorization", "Bearer " + owner)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"membershipId":"%s","assignment":"SUPERVISOR","primary":false}
                                """.formatted(supervisor.getId())))
                .andExpect(status().isOk());

        mockMvc.perform(get("/api/v1/projects/" + projectId).header("Authorization", "Bearer " + employeeToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.name").value("Restricted job"));
        mockMvc.perform(get("/api/v1/contracts?projectId=" + projectId).header("Authorization", "Bearer " + employeeToken))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/v1/projects/" + projectId).header("Authorization", "Bearer " + supervisorToken))
                .andExpect(status().isOk());
        createContract(owner, projectId, "C-200", "ACTIVE");
        mockMvc.perform(get("/api/v1/contracts?projectId=" + projectId).header("Authorization", "Bearer " + supervisorToken))
                .andExpect(status().isForbidden());

        String managerProject = createProject(managerToken, clientId, "P-300", "Manager job");
        mockMvc.perform(get("/api/v1/projects/" + managerProject).header("Authorization", "Bearer " + employeeToken))
                .andExpect(status().isNotFound());
        mockMvc.perform(delete("/api/v1/projects/" + projectId + "/members/" + employee.getId())
                        .header("Authorization", "Bearer " + managerToken))
                .andExpect(status().isNotFound());
    }

    @Test
    void anotherTenantCannotReadProjectsOrContracts() throws Exception {
        String ownerA = token(bootstrap("Alpha Projects", "Owner A", "alpha-projects@example.com", "ChangeMe_123"));
        String clientId = createClient(ownerA, "Alpha Client");
        String projectId = createProject(ownerA, clientId, "P-1", "Alpha job");
        String contractId = createContract(ownerA, projectId, "C-1", "DRAFT");

        Instant now = Instant.now();
        Tenant tenantB = tenantRepository.save(new Tenant(UUID.randomUUID(), "Beta Projects", "beta-projects", TenantStatus.ACTIVE, now));
        UserAccount userB = userAccountRepository.save(new UserAccount(
                UUID.randomUUID(), "beta-projects@example.com", passwordEncoder.encode("ChangeMe_123"), "Owner B", null, now));
        membershipRepository.save(new Membership(
                UUID.randomUUID(), tenantB.getId(), userB, roleRepository.findByCode(RoleCode.OWNER).orElseThrow(), now));
        String ownerB = loginToken("beta-projects@example.com");

        mockMvc.perform(get("/api/v1/projects/" + projectId).header("Authorization", "Bearer " + ownerB))
                .andExpect(status().isNotFound());
        mockMvc.perform(get("/api/v1/clients/" + clientId).header("Authorization", "Bearer " + ownerB))
                .andExpect(status().isNotFound());
        mockMvc.perform(get("/api/v1/contracts/" + contractId).header("Authorization", "Bearer " + ownerB))
                .andExpect(status().isNotFound());
        mockMvc.perform(get("/api/v1/projects").header("Authorization", "Bearer " + ownerB))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.length()").value(0));
    }

    @Test
    void clientUpdateIsReadBackAndHiddenFromAnotherTenant() throws Exception {
        String owner = token(bootstrap("Client Edit", "Owner C", "client-edit@example.com", "ChangeMe_123"));
        JsonNode created = read(mockMvc.perform(post("/api/v1/clients")
                        .header("Authorization", "Bearer " + owner)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"displayName":"Old Name","contactName":"Ravi","email":"ravi@example.com","phone":"111","billingLine1":"1 Road","billingCity":"Pune","billingCountry":"India","status":"ACTIVE"}
                                """))
                .andExpect(status().isOk())
                .andReturn());
        String clientId = created.path("data").path("id").asText();
        long version = created.path("data").path("version").asLong();

        mockMvc.perform(patch("/api/v1/clients/" + clientId)
                        .header("Authorization", "Bearer " + owner)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"displayName":"New Name","contactName":"Meera","email":"meera@example.com","phone":"222","billingLine1":"9 Wharf","billingCity":"Chennai","billingCountry":"India","status":"INACTIVE","version":%d}
                                """.formatted(version)))
                .andExpect(status().isOk());
        mockMvc.perform(get("/api/v1/clients/" + clientId).header("Authorization", "Bearer " + owner))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.displayName").value("New Name"))
                .andExpect(jsonPath("$.data.contactName").value("Meera"))
                .andExpect(jsonPath("$.data.email").value("meera@example.com"))
                .andExpect(jsonPath("$.data.billingCity").value("Chennai"))
                .andExpect(jsonPath("$.data.status").value("INACTIVE"));

        String other = otherTenantToken("other-client@example.com");
        mockMvc.perform(patch("/api/v1/clients/" + clientId)
                        .header("Authorization", "Bearer " + other)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"displayName":"Stolen","status":"ACTIVE","version":0}
                                """))
                .andExpect(status().isNotFound());
    }

    @Test
    void projectUpdateAndAssignmentStayInsideTheTenant() throws Exception {
        JsonNode ownerSession = bootstrap("Project Edit", "Owner P", "project-edit@example.com", "ChangeMe_123");
        String owner = token(ownerSession);
        UUID tenantId = UUID.fromString(ownerSession.path("user").path("tenantId").asText());
        Membership employee = member(tenantId, "project-employee@example.com", "Pat Employee", RoleCode.EMPLOYEE);
        Membership manager = member(tenantId, "project-manager@example.com", "Pat Manager", RoleCode.PROJECT_MANAGER);
        String employeeToken = loginToken("project-employee@example.com");
        String managerToken = loginToken("project-manager@example.com");
        String clientId = createClient(owner, "Edit Client");
        JsonNode created = read(mockMvc.perform(post("/api/v1/projects")
                        .header("Authorization", "Bearer " + owner)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(projectBody(clientId, "P-EDIT", "Before")))
                .andExpect(status().isOk())
                .andReturn());
        String projectId = created.path("data").path("id").asText();
        long version = created.path("data").path("version").asLong();

        mockMvc.perform(patch("/api/v1/projects/" + projectId)
                        .header("Authorization", "Bearer " + owner)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"projectNumber":"P-EDIT","name":"After","description":"Updated scope","clientId":"%s","status":"ON_HOLD","plannedStartDate":"2026-03-01","plannedCompletionDate":"2026-09-30","version":%d}
                                """.formatted(clientId, version)))
                .andExpect(status().isOk());
        mockMvc.perform(get("/api/v1/projects/" + projectId).header("Authorization", "Bearer " + owner))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.name").value("After"))
                .andExpect(jsonPath("$.data.description").value("Updated scope"))
                .andExpect(jsonPath("$.data.status").value("ON_HOLD"))
                .andExpect(jsonPath("$.data.plannedStartDate").value("2026-03-01"))
                .andExpect(jsonPath("$.data.plannedCompletionDate").value("2026-09-30"))
                .andExpect(jsonPath("$.data.originalValue").doesNotExist());

        mockMvc.perform(post("/api/v1/projects/" + projectId + "/members")
                        .header("Authorization", "Bearer " + employeeToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"membershipId":"%s","assignment":"MEMBER","primary":false}
                                """.formatted(employee.getId())))
                .andExpect(status().isForbidden());
        mockMvc.perform(post("/api/v1/projects/" + projectId + "/members")
                        .header("Authorization", "Bearer " + managerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"membershipId":"%s","assignment":"MEMBER","primary":false}
                                """.formatted(employee.getId())))
                .andExpect(status().isNotFound());

        mockMvc.perform(post("/api/v1/projects/" + projectId + "/members")
                        .header("Authorization", "Bearer " + owner)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"membershipId":"%s","assignment":"MANAGER","primary":true}
                                """.formatted(manager.getId())))
                .andExpect(status().isOk());
        mockMvc.perform(post("/api/v1/projects/" + projectId + "/members")
                        .header("Authorization", "Bearer " + managerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"membershipId":"%s","assignment":"MEMBER","primary":false}
                                """.formatted(employee.getId())))
                .andExpect(status().isOk());

        Membership outsider = member(otherTenant("foreign-owner@example.com").getId(), "foreign-employee@example.com", "Outsider", RoleCode.EMPLOYEE);
        mockMvc.perform(post("/api/v1/projects/" + projectId + "/members")
                        .header("Authorization", "Bearer " + owner)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"membershipId":"%s","assignment":"MEMBER","primary":false}
                                """.formatted(outsider.getId())))
                .andExpect(status().isNotFound());
        assertThrows(DataAccessException.class, () -> jdbcTemplate.update("""
                insert into project_members (id, tenant_id, project_id, membership_id, assignment, created_at)
                values (?, ?, ?, ?, 'MEMBER', now())
                """, UUID.randomUUID(), tenantId, UUID.fromString(projectId), outsider.getId()));
    }

    @Test
    void contractDatesAndRevisionsStayOnTheSameProject() throws Exception {
        String owner = token(bootstrap("Contract Dates", "Owner D", "contract-dates@example.com", "ChangeMe_123"));
        String clientId = createClient(owner, "Date Client");
        String projectId = createProject(owner, clientId, "P-DATE", "Dated job");
        String otherProject = createProject(owner, clientId, "P-OTHER", "Other job");
        JsonNode created = read(mockMvc.perform(post("/api/v1/contracts")
                        .header("Authorization", "Bearer " + owner)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(contractBody(projectId, "C-DATE", "100000.00", "ACTIVE", null)))
                .andExpect(status().isOk())
                .andReturn());
        String contractId = created.path("data").path("id").asText();
        mockMvc.perform(get("/api/v1/contracts/" + contractId).header("Authorization", "Bearer " + owner))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.awardDate").value("2026-01-15"))
                .andExpect(jsonPath("$.data.commencementDate").value("2026-02-01"))
                .andExpect(jsonPath("$.data.completionDate").value("2026-12-31"))
                .andExpect(jsonPath("$.data.currency").value("INR"))
                .andExpect(jsonPath("$.data.originalValue").value("100000.00"));

        JsonNode revision = read(mockMvc.perform(post("/api/v1/contracts/" + contractId + "/revisions")
                        .header("Authorization", "Bearer " + owner))
                .andExpect(status().isOk())
                .andReturn());
        mockMvc.perform(get("/api/v1/contracts/" + contractId).header("Authorization", "Bearer " + owner))
                .andExpect(jsonPath("$.data.revisionNumber").value(1))
                .andExpect(jsonPath("$.data.originalValue").value("100000.00"))
                .andExpect(jsonPath("$.data.awardDate").value("2026-01-15"));
        assertEquals(contractId, revision.path("data").path("supersedesContractId").asText());
        assertEquals(projectId, revision.path("data").path("projectId").asText());

        mockMvc.perform(patch("/api/v1/contracts/" + revision.path("data").path("id").asText())
                        .header("Authorization", "Bearer " + owner)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(contractBody(otherProject, "C-DATE", "100000.00", "DRAFT", 0)))
                .andExpect(status().isBadRequest());

        String other = otherTenantToken("other-contract@example.com");
        mockMvc.perform(post("/api/v1/contracts/" + contractId + "/revisions")
                        .header("Authorization", "Bearer " + other))
                .andExpect(status().isNotFound());
    }

    @Test
    void adminSeesTenantProjectsAndCannotCrossTenants() throws Exception {
        JsonNode ownerSession = bootstrap("Admin Scope", "Owner A", "admin-scope@example.com", "ChangeMe_123");
        String owner = token(ownerSession);
        UUID tenantId = UUID.fromString(ownerSession.path("user").path("tenantId").asText());
        member(tenantId, "admin-user@example.com", "Ada Admin", RoleCode.ADMIN);
        String admin = loginToken("admin-user@example.com");
        String clientId = createClient(owner, "Admin Client");
        String projectId = createProject(owner, clientId, "P-ADMIN", "Company project");

        mockMvc.perform(get("/api/v1/auth/me").header("Authorization", "Bearer " + admin))
                .andExpect(jsonPath("$.data.role").value("ADMIN"))
                .andExpect(jsonPath("$.data.permissions[?(@ == 'projects:write')]").exists())
                .andExpect(jsonPath("$.data.permissions[?(@ == 'contracts:write')]").exists());
        mockMvc.perform(get("/api/v1/projects/" + projectId).header("Authorization", "Bearer " + admin))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.name").value("Company project"));

        Tenant other = otherTenant("admin-other@example.com");
        Membership foreign = membershipRepository.findAll().stream()
                .filter(item -> item.getTenantId().equals(other.getId()))
                .findFirst()
                .orElseThrow();
        mockMvc.perform(post("/api/v1/projects/" + projectId + "/members")
                        .header("Authorization", "Bearer " + admin)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"membershipId":"%s","assignment":"MEMBER","primary":false}
                                """.formatted(foreign.getId())))
                .andExpect(status().isNotFound());
        mockMvc.perform(get("/api/v1/projects").header("Authorization", "Bearer " + loginToken("admin-other@example.com")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.length()").value(0));
        Integer constraint = jdbcTemplate.queryForObject(
                "select count(*) from pg_constraint where conname = 'fk_project_members_membership_tenant'", Integer.class);
        assertEquals(1, constraint);
    }

    private Tenant otherTenant(String email) {
        Instant now = Instant.now();
        Tenant tenant = tenantRepository.save(new Tenant(UUID.randomUUID(), "Other " + email, "other-" + email.hashCode(), TenantStatus.ACTIVE, now));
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

    private Membership member(UUID tenantId, String email, String name, RoleCode role) {
        Instant now = Instant.now();
        UserAccount user = userAccountRepository.save(new UserAccount(
                UUID.randomUUID(), email, passwordEncoder.encode("ChangeMe_123"), name, null, now));
        return membershipRepository.save(new Membership(
                UUID.randomUUID(), tenantId, user, roleRepository.findByCode(role).orElseThrow(), now));
    }

    private String createClient(String token, String name) throws Exception {
        JsonNode created = read(mockMvc.perform(post("/api/v1/clients")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"displayName":"%s","contactName":"Ravi","email":"ravi@example.com","phone":"999","billingLine1":"12 Site Road","billingCity":"Pune","billingCountry":"India","status":"ACTIVE"}
                                """.formatted(name)))
                .andExpect(status().isOk())
                .andReturn());
        return created.path("data").path("id").asText();
    }

    private String createProject(String token, String clientId, String number, String name) throws Exception {
        JsonNode created = read(mockMvc.perform(post("/api/v1/projects")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(projectBody(clientId, number, name)))
                .andExpect(status().isOk())
                .andReturn());
        return created.path("data").path("id").asText();
    }

    private String createContract(String token, String projectId, String number, String status) throws Exception {
        JsonNode created = read(mockMvc.perform(post("/api/v1/contracts")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(contractBody(projectId, number, "100000.00", status, null)))
                .andExpect(status().isOk())
                .andReturn());
        assertFalse(created.path("data").path("projectId").asText().isBlank());
        assertTrue(created.path("data").path("projectId").asText().equals(projectId));
        return created.path("data").path("id").asText();
    }

    private String projectBody(String clientId, String number, String name) {
        return """
                {"projectNumber":"%s","name":"%s","description":"Depot work","clientId":"%s","status":"ACTIVE","plannedStartDate":"2026-01-01","plannedCompletionDate":"2026-12-31"}
                """.formatted(number, name, clientId);
    }

    private String contractBody(String projectId, String number, String value, String status, Integer version) {
        String versionField = version == null ? "" : ",\"version\":" + version;
        return """
                {"projectId":"%s","contractNumber":"%s","contractType":"Item rate","currency":"INR","originalValue":"%s","awardDate":"2026-01-15","commencementDate":"2026-02-01","completionDate":"2026-12-31","status":"%s"%s}
                """.formatted(projectId, number, value, status, versionField);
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
