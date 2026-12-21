package com.workora.sites;

import com.fasterxml.jackson.databind.JsonNode;
import com.workora.WorkoraIntegrationTest;
import com.workora.identity.domain.Membership;
import com.workora.identity.domain.RoleCode;
import com.workora.identity.domain.UserAccount;
import com.workora.identity.repo.MembershipRepository;
import com.workora.identity.repo.RoleRepository;
import com.workora.identity.repo.UserAccountRepository;
import com.workora.sites.service.SiteRowLockGate;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.RepeatedTest;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.test.web.servlet.MvcResult;

import java.time.Instant;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.reset;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class SiteAssignmentConcurrencyTest extends WorkoraIntegrationTest {

    @MockitoSpyBean
    private SiteRowLockGate siteRowLockGate;

    @Autowired
    private UserAccountRepository userAccountRepository;
    @Autowired
    private MembershipRepository membershipRepository;
    @Autowired
    private RoleRepository roleRepository;
    @Autowired
    private PasswordEncoder passwordEncoder;

    @AfterEach
    void resetSiteLockSpy() {
        reset(siteRowLockGate);
    }

    @RepeatedTest(8)
    void assignmentThenCompletionLeavesNoCurrentAssignments() throws Exception {
        Fixture fixture = setup("assign-first");
        CountDownLatch acquired = new CountDownLatch(1);
        CountDownLatch release = new CountDownLatch(1);
        holdFirstSiteLock(acquired, release);

        ExecutorService pool = Executors.newFixedThreadPool(2);
        try {
            Future<MvcResult> assign = pool.submit(() -> assign(fixture, "MEMBER"));
            assertTrue(acquired.await(5, TimeUnit.SECONDS), "Assignment did not acquire the site row lock");

            Future<MvcResult> complete = pool.submit(() -> complete(fixture));
            waitForBlockedSiteLockWaiter();
            release.countDown();

            assertEquals(200, assign.get(10, TimeUnit.SECONDS).getResponse().getStatus());
            assertEquals(200, complete.get(10, TimeUnit.SECONDS).getResponse().getStatus());
        } finally {
            release.countDown();
            pool.shutdownNow();
        }

        assertSiteClosedWithoutCurrentAssignments(fixture, "COMPLETED");
    }

    @RepeatedTest(8)
    void completionThenAssignmentReturnsSiteClosed() throws Exception {
        Fixture fixture = setup("complete-first");
        CountDownLatch acquired = new CountDownLatch(1);
        CountDownLatch release = new CountDownLatch(1);
        holdFirstSiteLock(acquired, release);

        ExecutorService pool = Executors.newFixedThreadPool(2);
        try {
            Future<MvcResult> complete = pool.submit(() -> complete(fixture));
            assertTrue(acquired.await(5, TimeUnit.SECONDS), "Completion did not acquire the site row lock");

            Future<MvcResult> assign = pool.submit(() -> assign(fixture, "VIEWER"));
            waitForBlockedSiteLockWaiter();
            release.countDown();

            assertEquals(200, complete.get(10, TimeUnit.SECONDS).getResponse().getStatus());
            MvcResult assigned = assign.get(10, TimeUnit.SECONDS);
            assertEquals(409, assigned.getResponse().getStatus());
            assertEquals("SITE_CLOSED", objectMapper.readTree(assigned.getResponse().getContentAsString())
                    .path("error").path("code").asText());
        } finally {
            release.countDown();
            pool.shutdownNow();
        }

        assertSiteClosedWithoutCurrentAssignments(fixture, "COMPLETED");
        assertEquals(0, jdbcTemplate.queryForObject(
                "select count(*) from site_assignments where site_id = ?::uuid", Integer.class, fixture.siteId()));
    }

    @Test
    void ordinaryAssignmentToActiveSiteSucceeds() throws Exception {
        Fixture fixture = setup("ordinary-assign");
        mockMvc.perform(post("/api/v1/sites/" + fixture.siteId() + "/assignments")
                        .header("Authorization", "Bearer " + fixture.ownerToken())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(assignBody(fixture.memberId(), "SUPERVISOR")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.assignment").value("SUPERVISOR"))
                .andExpect(jsonPath("$.data.current").value(true));
        mockMvc.perform(get("/api/v1/sites/" + fixture.siteId() + "/assignments?current=true")
                        .header("Authorization", "Bearer " + fixture.ownerToken()))
                .andExpect(jsonPath("$.data.length()").value(1));
    }

    @Test
    void assignmentToCompletedOrCancelledSiteReturnsConflict() throws Exception {
        Fixture fixture = setup("already-closed");
        mockMvc.perform(patch("/api/v1/sites/" + fixture.siteId())
                        .header("Authorization", "Bearer " + fixture.ownerToken())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(siteBody("Yard", "YD-1", "COMPLETED", fixture.version())))
                .andExpect(status().isOk());
        mockMvc.perform(post("/api/v1/sites/" + fixture.siteId() + "/assignments")
                        .header("Authorization", "Bearer " + fixture.ownerToken())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(assignBody(fixture.memberId(), "MEMBER")))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.error.code").value("SITE_CLOSED"));

        JsonNode cancelled = objectMapper.readTree(mockMvc.perform(post("/api/v1/projects/" + fixture.projectId() + "/sites")
                        .header("Authorization", "Bearer " + fixture.ownerToken())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(siteBody("Yard B", "YD-2", "ACTIVE", null)))
                .andExpect(status().isOk())
                .andReturn()
                .getResponse()
                .getContentAsString());
        String cancelledId = cancelled.path("data").path("id").asText();
        mockMvc.perform(patch("/api/v1/sites/" + cancelledId)
                        .header("Authorization", "Bearer " + fixture.ownerToken())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(siteBody("Yard B", "YD-2", "CANCELLED", cancelled.path("data").path("version").asLong())))
                .andExpect(status().isOk());
        mockMvc.perform(post("/api/v1/sites/" + cancelledId + "/assignments")
                        .header("Authorization", "Bearer " + fixture.ownerToken())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(assignBody(fixture.memberId(), "MEMBER")))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.error.code").value("SITE_CLOSED"));
        mockMvc.perform(get("/api/v1/sites/" + cancelledId + "/assignments?current=true")
                        .header("Authorization", "Bearer " + fixture.ownerToken()))
                .andExpect(jsonPath("$.data.length()").value(0));
    }

    private void holdFirstSiteLock(CountDownLatch acquired, CountDownLatch release) {
        AtomicBoolean first = new AtomicBoolean(true);
        doAnswer(invocation -> {
            if (first.compareAndSet(true, false)) {
                acquired.countDown();
                if (!release.await(10, TimeUnit.SECONDS)) {
                    throw new IllegalStateException("Timed out holding the site row lock");
                }
            }
            return null;
        }).when(siteRowLockGate).afterAcquired(any());
    }

    private void waitForBlockedSiteLockWaiter() throws InterruptedException {
        for (int attempt = 0; attempt < 100; attempt++) {
            Integer waiters = jdbcTemplate.queryForObject(
                    """
                    select count(*)
                    from pg_stat_activity
                    where wait_event_type = 'Lock'
                      and query ilike '% from sites %'
                    """,
                    Integer.class);
            if (waiters != null && waiters >= 1) {
                return;
            }
            Thread.sleep(20);
        }
        throw new IllegalStateException("Second request did not wait on the site row lock");
    }

    private void assertSiteClosedWithoutCurrentAssignments(Fixture fixture, String status) {
        assertEquals(status, jdbcTemplate.queryForObject(
                "select status from sites where id = ?::uuid", String.class, fixture.siteId()));
        assertEquals(0, jdbcTemplate.queryForObject(
                "select count(*) from site_assignments where site_id = ?::uuid and ends_at is null",
                Integer.class, fixture.siteId()));
    }

    private MvcResult assign(Fixture fixture, String role) throws Exception {
        return mockMvc.perform(post("/api/v1/sites/" + fixture.siteId() + "/assignments")
                        .header("Authorization", "Bearer " + fixture.ownerToken())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(assignBody(fixture.memberId(), role)))
                .andReturn();
    }

    private MvcResult complete(Fixture fixture) throws Exception {
        return mockMvc.perform(patch("/api/v1/sites/" + fixture.siteId())
                        .header("Authorization", "Bearer " + fixture.ownerToken())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(siteBody("Yard", "YD-1", "COMPLETED", fixture.version())))
                .andReturn();
    }

    private Fixture setup(String label) throws Exception {
        String email = label + "-" + UUID.randomUUID() + "@example.com";
        JsonNode session = bootstrap("Lock Co " + label, "Owner L", email, "ChangeMe_123");
        String owner = session.path("accessToken").asText();
        UUID tenantId = UUID.fromString(session.path("user").path("tenantId").asText());
        Membership member = member(tenantId, "crew-" + UUID.randomUUID() + "@example.com", "Crew", RoleCode.EMPLOYEE);
        String clientId = createClient(owner, "Lock Client " + label);
        String projectId = createProject(owner, clientId, "P-" + label.substring(0, Math.min(8, label.length())).toUpperCase(),
                "Lock job");
        JsonNode created = objectMapper.readTree(mockMvc.perform(post("/api/v1/projects/" + projectId + "/sites")
                        .header("Authorization", "Bearer " + owner)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(siteBody("Yard", "YD-1", "ACTIVE", null)))
                .andExpect(status().isOk())
                .andReturn()
                .getResponse()
                .getContentAsString());
        return new Fixture(
                owner,
                projectId,
                created.path("data").path("id").asText(),
                member.getId(),
                created.path("data").path("version").asLong());
    }

    private Membership member(UUID tenantId, String email, String name, RoleCode role) {
        Instant now = Instant.now();
        UserAccount user = userAccountRepository.save(new UserAccount(
                UUID.randomUUID(), email, passwordEncoder.encode("ChangeMe_123"), name, null, now));
        return membershipRepository.save(new Membership(
                UUID.randomUUID(), tenantId, user, roleRepository.findByCode(role).orElseThrow(), now));
    }

    private String createClient(String token, String name) throws Exception {
        JsonNode created = objectMapper.readTree(mockMvc.perform(post("/api/v1/clients")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"displayName":"%s","status":"ACTIVE"}
                                """.formatted(name)))
                .andExpect(status().isOk())
                .andReturn()
                .getResponse()
                .getContentAsString());
        return created.path("data").path("id").asText();
    }

    private String createProject(String token, String clientId, String number, String name) throws Exception {
        JsonNode created = objectMapper.readTree(mockMvc.perform(post("/api/v1/projects")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"projectNumber":"%s","name":"%s","clientId":"%s","status":"ACTIVE"}
                                """.formatted(number, name, clientId)))
                .andExpect(status().isOk())
                .andReturn()
                .getResponse()
                .getContentAsString());
        return created.path("data").path("id").asText();
    }

    private String siteBody(String name, String code, String status, Long version) {
        String versionField = version == null ? "" : ",\"version\":" + version;
        return """
                {"name":"%s","siteCode":"%s","description":"Platform work","city":"Pune","country":"India","locationLabel":"km 12","status":"%s","startDate":"2026-01-01","expectedCompletionDate":"2026-12-31"%s}
                """.formatted(name, code, status, versionField);
    }

    private String assignBody(UUID membershipId, String assignment) {
        return """
                {"membershipId":"%s","assignment":"%s"}
                """.formatted(membershipId, assignment);
    }

    private record Fixture(String ownerToken, String projectId, String siteId, UUID memberId, long version) {
    }
}
