package com.workora.workforce;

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
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class WorkerApiTest extends WorkoraIntegrationTest {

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
    void ownerCreatesListsUpdatesAndDeactivatesWorkers() throws Exception {
        JsonNode ownerSession = bootstrap("Crew Co", "Asha Rao", "workforce-owner@example.com", "ChangeMe_123");
        String owner = token(ownerSession);
        UUID tenantId = UUID.fromString(ownerSession.path("user").path("tenantId").asText());
        Membership linked = member(tenantId, "linked-login@example.com", "Linked Login", RoleCode.EMPLOYEE);

        JsonNode created = read(mockMvc.perform(post("/api/v1/workers")
                        .header("Authorization", "Bearer " + owner)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(workerBody("W-100", "Ravi Kumar", "CONTRACTOR", "ACTIVE", linked.getId(), null)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.workerCode").value("W-100"))
                .andExpect(jsonPath("$.data.fullName").value("Ravi Kumar"))
                .andExpect(jsonPath("$.data.employmentType").value("CONTRACTOR"))
                .andExpect(jsonPath("$.data.status").value("ACTIVE"))
                .andExpect(jsonPath("$.data.membershipName").value("Linked Login"))
                .andExpect(jsonPath("$.data.membershipEmail").value("linked-login@example.com"))
                .andReturn());
        String workerId = created.path("data").path("id").asText();
        long version = created.path("data").path("version").asLong();

        mockMvc.perform(get("/api/v1/workers?q=ravi")
                        .header("Authorization", "Bearer " + owner))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data[0].fullName").value("Ravi Kumar"))
                .andExpect(jsonPath("$.meta.totalElements").value(1));

        mockMvc.perform(post("/api/v1/workers")
                        .header("Authorization", "Bearer " + owner)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(workerBody("w-100", "Duplicate", "EMPLOYEE", "ACTIVE", null, null)))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.error.code").value("DUPLICATE_WORKER_CODE"));

        JsonNode inactive = read(mockMvc.perform(patch("/api/v1/workers/" + workerId)
                        .header("Authorization", "Bearer " + owner)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(workerBody("W-100", "Ravi Kumar", "CONTRACTOR", "INACTIVE", linked.getId(), version)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("INACTIVE"))
                .andExpect(jsonPath("$.data.membershipName").value("Linked Login"))
                .andReturn());

        mockMvc.perform(get("/api/v1/workers?status=INACTIVE")
                        .header("Authorization", "Bearer " + owner))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data[0].id").value(workerId));

        mockMvc.perform(patch("/api/v1/workers/" + workerId)
                        .header("Authorization", "Bearer " + owner)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(workerBody("W-100", "Ravi Kumar", "CONTRACTOR", "ACTIVE", null, version)))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.error.code").value("STALE_VERSION"));

        mockMvc.perform(patch("/api/v1/workers/" + workerId)
                        .header("Authorization", "Bearer " + owner)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(workerBody("W-100", "Ravi Kumar", "TEMPORARY", "ACTIVE", null,
                                inactive.path("data").path("version").asLong())))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("ACTIVE"))
                .andExpect(jsonPath("$.data.employmentType").value("TEMPORARY"))
                .andExpect(jsonPath("$.data.membershipName").value("Linked Login"));
    }

    @Test
    void patchOmitsPreserveExistingMembershipAndStatus() throws Exception {
        JsonNode ownerSession = bootstrap("Patch Co", "Owner P", "workforce-patch@example.com", "ChangeMe_123");
        String owner = token(ownerSession);
        UUID tenantId = UUID.fromString(ownerSession.path("user").path("tenantId").asText());
        Membership linked = member(tenantId, "patch-link@example.com", "Patch Login", RoleCode.EMPLOYEE);

        JsonNode created = read(mockMvc.perform(post("/api/v1/workers")
                        .header("Authorization", "Bearer " + owner)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(workerBody("W-400", "Meena Nair", "EMPLOYEE", "ACTIVE", linked.getId(), null)))
                .andExpect(status().isOk())
                .andReturn());
        String workerId = created.path("data").path("id").asText();

        JsonNode inactive = read(mockMvc.perform(patch("/api/v1/workers/" + workerId)
                        .header("Authorization", "Bearer " + owner)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(workerBody("W-400", "Meena Nair", "EMPLOYEE", "INACTIVE", linked.getId(),
                                created.path("data").path("version").asLong())))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("INACTIVE"))
                .andExpect(jsonPath("$.data.membershipName").value("Patch Login"))
                .andReturn());
        long inactiveVersion = inactive.path("data").path("version").asLong();

        JsonNode omitted = read(mockMvc.perform(patch("/api/v1/workers/" + workerId)
                        .header("Authorization", "Bearer " + owner)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"version":%s,"designation":"Foreman"}
                                """.formatted(inactiveVersion)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("INACTIVE"))
                .andExpect(jsonPath("$.data.membershipId").value(linked.getId().toString()))
                .andExpect(jsonPath("$.data.membershipName").value("Patch Login"))
                .andExpect(jsonPath("$.data.designation").value("Foreman"))
                .andReturn());

        JsonNode reactivated = read(mockMvc.perform(patch("/api/v1/workers/" + workerId)
                        .header("Authorization", "Bearer " + owner)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"version":%s,"status":"ACTIVE"}
                                """.formatted(omitted.path("data").path("version").asLong())))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("ACTIVE"))
                .andExpect(jsonPath("$.data.membershipName").value("Patch Login"))
                .andReturn());

        JsonNode unlinked = read(mockMvc.perform(patch("/api/v1/workers/" + workerId)
                        .header("Authorization", "Bearer " + owner)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"version":%s,"membershipId":null}
                                """.formatted(reactivated.path("data").path("version").asLong())))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("ACTIVE"))
                .andExpect(jsonPath("$.data.membershipId").doesNotExist())
                .andExpect(jsonPath("$.data.membershipName").doesNotExist())
                .andReturn());

        mockMvc.perform(patch("/api/v1/workers/" + workerId)
                        .header("Authorization", "Bearer " + owner)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"version":%s,"status":"INACTIVE"}
                                """.formatted(reactivated.path("data").path("version").asLong())))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.error.code").value("STALE_VERSION"));

        mockMvc.perform(get("/api/v1/workers/" + workerId).header("Authorization", "Bearer " + owner))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("ACTIVE"))
                .andExpect(jsonPath("$.data.version").value(unlinked.path("data").path("version").asLong()));
    }

    @Test
    void rolesAndTenantsAreIsolated() throws Exception {
        JsonNode ownerSession = bootstrap("Gate Co", "Owner G", "workforce-gate@example.com", "ChangeMe_123");
        String owner = token(ownerSession);
        UUID tenantId = UUID.fromString(ownerSession.path("user").path("tenantId").asText());
        Membership supervisor = member(tenantId, "wf-supervisor@example.com", "Sue Supervisor", RoleCode.SITE_SUPERVISOR);
        member(tenantId, "wf-accountant@example.com", "Ann Accountant", RoleCode.ACCOUNTANT);
        member(tenantId, "wf-employee@example.com", "Eli Employee", RoleCode.EMPLOYEE);
        String supervisorToken = loginToken("wf-supervisor@example.com");
        String accountantToken = loginToken("wf-accountant@example.com");
        String employeeToken = loginToken("wf-employee@example.com");

        JsonNode created = read(mockMvc.perform(post("/api/v1/workers")
                        .header("Authorization", "Bearer " + owner)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(workerBody("W-200", "Site Hand", "TEMPORARY", "ACTIVE", null, null)))
                .andExpect(status().isOk())
                .andReturn());
        String workerId = created.path("data").path("id").asText();

        mockMvc.perform(get("/api/v1/workers/" + workerId).header("Authorization", "Bearer " + supervisorToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.fullName").value("Site Hand"));
        mockMvc.perform(post("/api/v1/workers")
                        .header("Authorization", "Bearer " + supervisorToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(workerBody("W-201", "Blocked", "EMPLOYEE", "ACTIVE", null, null)))
                .andExpect(status().isForbidden());

        mockMvc.perform(get("/api/v1/workers").header("Authorization", "Bearer " + accountantToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data[0].workerCode").value("W-200"));
        mockMvc.perform(patch("/api/v1/workers/" + workerId)
                        .header("Authorization", "Bearer " + accountantToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(workerBody("W-200", "Site Hand", "TEMPORARY", "INACTIVE", null, 0L)))
                .andExpect(status().isForbidden());

        mockMvc.perform(get("/api/v1/workers").header("Authorization", "Bearer " + employeeToken))
                .andExpect(status().isForbidden());

        String other = otherTenantToken("foreign-workforce@example.com");
        mockMvc.perform(get("/api/v1/workers/" + workerId).header("Authorization", "Bearer " + other))
                .andExpect(status().isNotFound());
        mockMvc.perform(patch("/api/v1/workers/" + workerId)
                        .header("Authorization", "Bearer " + owner)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(workerBody("W-200", "Site Hand", "TEMPORARY", "ACTIVE", supervisor.getId(),
                                created.path("data").path("version").asLong())))
                .andExpect(status().isOk());
    }

    @Test
    void membershipLinksStayOnTheSameTenantAndUnique() throws Exception {
        JsonNode ownerSession = bootstrap("Link Co", "Owner L", "workforce-link@example.com", "ChangeMe_123");
        String owner = token(ownerSession);
        UUID tenantId = UUID.fromString(ownerSession.path("user").path("tenantId").asText());
        Membership first = member(tenantId, "first-link@example.com", "First Login", RoleCode.EMPLOYEE);
        Membership second = member(tenantId, "second-link@example.com", "Second Login", RoleCode.EMPLOYEE);
        Tenant other = otherTenant("foreign-link-owner@example.com");
        Membership foreign = member(other.getId(), "foreign-link@example.com", "Foreign Login", RoleCode.EMPLOYEE);

        JsonNode firstWorker = read(mockMvc.perform(post("/api/v1/workers")
                        .header("Authorization", "Bearer " + owner)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(workerBody("W-300", "First Worker", "EMPLOYEE", "ACTIVE", first.getId(), null)))
                .andExpect(status().isOk())
                .andReturn());

        mockMvc.perform(post("/api/v1/workers")
                        .header("Authorization", "Bearer " + owner)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(workerBody("W-301", "Second Worker", "CONTRACTOR", "ACTIVE", first.getId(), null)))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.error.code").value("MEMBERSHIP_LINKED"));

        mockMvc.perform(post("/api/v1/workers")
                        .header("Authorization", "Bearer " + owner)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(workerBody("W-302", "Foreign Link", "CONTRACTOR", "ACTIVE", foreign.getId(), null)))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.error.message").value("Member not found"));

        mockMvc.perform(post("/api/v1/workers")
                        .header("Authorization", "Bearer " + owner)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(workerBody("W-303", "Second Worker", "CONTRACTOR", "ACTIVE", second.getId(), null)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.membershipName").value("Second Login"));

        mockMvc.perform(get("/api/v1/auth/me").header("Authorization", "Bearer " + loginToken("first-link@example.com")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.email").value("first-link@example.com"));
        assertEquals(first.getId().toString(), firstWorker.path("data").path("membershipId").asText());
    }

    private String workerBody(String code, String name, String type, String status, UUID membershipId, Long version) {
        String membershipField = membershipId == null ? "" : ",\"membershipId\":\"" + membershipId + "\"";
        String versionField = version == null ? "" : ",\"version\":" + version;
        return """
                {"workerCode":"%s","fullName":"%s","phone":"9990001111","email":"ravi@example.com","designation":"Jointer","employmentType":"%s","status":"%s","joiningDate":"2026-01-15","notes":"Night gang"%s%s}
                """.formatted(code, name, type, status, membershipField, versionField);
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
