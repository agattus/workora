package com.workora.projects;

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
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.test.web.servlet.MvcResult;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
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
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class ProjectMemberLifecycleConcurrencyTest extends WorkoraIntegrationTest {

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
    void assignmentThenRemovalLeavesNoCurrentAssignmentForRemovedMember() throws Exception {
        Fixture fixture = setup("assign-first", false);
        CountDownLatch acquired = new CountDownLatch(1);
        CountDownLatch release = new CountDownLatch(1);
        holdFirstSiteLock(acquired, release);

        ExecutorService pool = Executors.newFixedThreadPool(2);
        try {
            Future<MvcResult> assign = pool.submit(() -> assign(fixture, "MEMBER"));
            assertTrue(acquired.await(5, TimeUnit.SECONDS), "Assignment did not acquire the site row lock");

            Future<MvcResult> remove = pool.submit(() -> remove(fixture));
            waitForBlockedSiteLockWaiter();
            release.countDown();

            assertEquals(200, assign.get(10, TimeUnit.SECONDS).getResponse().getStatus());
            assertEquals(200, remove.get(10, TimeUnit.SECONDS).getResponse().getStatus());
        } finally {
            release.countDown();
            pool.shutdownNow();
        }
        assertRemovedWithoutCurrentAssignment(fixture);
    }

    @RepeatedTest(8)
    void removalThenAssignmentDoesNotLeaveOrphanCurrentAssignment() throws Exception {
        Fixture fixture = setup("remove-first", false);
        CountDownLatch acquired = new CountDownLatch(1);
        CountDownLatch release = new CountDownLatch(1);
        holdFirstSiteLock(acquired, release);

        ExecutorService pool = Executors.newFixedThreadPool(2);
        try {
            Future<MvcResult> remove = pool.submit(() -> remove(fixture));
            assertTrue(acquired.await(5, TimeUnit.SECONDS), "Removal did not acquire the site row lock");

            Future<MvcResult> assign = pool.submit(() -> assign(fixture, "VIEWER"));
            waitForBlockedSiteLockWaiter();
            release.countDown();

            assertEquals(200, remove.get(10, TimeUnit.SECONDS).getResponse().getStatus());
            int assignedStatus = assign.get(10, TimeUnit.SECONDS).getResponse().getStatus();
            assertTrue(assignedStatus == 200 || assignedStatus == 404, "Unexpected assign status " + assignedStatus);
        } finally {
            release.countDown();
            pool.shutdownNow();
        }
        assertNoOrphanCurrentAssignment(fixture);
    }

    @RepeatedTest(8)
    void assignmentUpdateThenRemovalEndsTheCurrentAssignment() throws Exception {
        Fixture fixture = setup("update-first", true);
        CountDownLatch acquired = new CountDownLatch(1);
        CountDownLatch release = new CountDownLatch(1);
        holdFirstSiteLock(acquired, release);

        ExecutorService pool = Executors.newFixedThreadPool(2);
        try {
            Future<MvcResult> update = pool.submit(() -> assign(fixture, "VIEWER"));
            assertTrue(acquired.await(5, TimeUnit.SECONDS), "Assignment update did not acquire the site row lock");

            Future<MvcResult> remove = pool.submit(() -> remove(fixture));
            waitForBlockedSiteLockWaiter();
            release.countDown();

            assertEquals(200, update.get(10, TimeUnit.SECONDS).getResponse().getStatus());
            assertEquals(200, remove.get(10, TimeUnit.SECONDS).getResponse().getStatus());
        } finally {
            release.countDown();
            pool.shutdownNow();
        }
        assertRemovedWithoutCurrentAssignment(fixture);
    }

    @RepeatedTest(8)
    void removalThenAssignmentUpdateDoesNotLeaveOrphanCurrentAssignment() throws Exception {
        Fixture fixture = setup("update-remove-first", true);
        CountDownLatch acquired = new CountDownLatch(1);
        CountDownLatch release = new CountDownLatch(1);
        holdFirstSiteLock(acquired, release);

        ExecutorService pool = Executors.newFixedThreadPool(2);
        try {
            Future<MvcResult> remove = pool.submit(() -> remove(fixture));
            assertTrue(acquired.await(5, TimeUnit.SECONDS), "Removal did not acquire the site row lock");

            Future<MvcResult> update = pool.submit(() -> assign(fixture, "VIEWER"));
            waitForBlockedSiteLockWaiter();
            release.countDown();

            assertEquals(200, remove.get(10, TimeUnit.SECONDS).getResponse().getStatus());
            int updateStatus = update.get(10, TimeUnit.SECONDS).getResponse().getStatus();
            assertTrue(updateStatus == 200 || updateStatus == 404 || updateStatus == 409,
                    "Unexpected update status " + updateStatus);
        } finally {
            release.countDown();
            pool.shutdownNow();
        }
        assertNoOrphanCurrentAssignment(fixture);
    }

    @RepeatedTest(8)
    void submitThenRemovalKeepsSubmittedReportAndEndsAssignment() throws Exception {
        Fixture fixture = setup("submit-first", true);
        JsonNode draft = objectMapper.readTree(createReport(fixture).getResponse().getContentAsString());
        CountDownLatch acquired = new CountDownLatch(1);
        CountDownLatch release = new CountDownLatch(1);
        holdFirstSiteLock(acquired, release);

        ExecutorService pool = Executors.newFixedThreadPool(2);
        try {
            Future<MvcResult> submit = pool.submit(() -> submit(fixture, draft.path("data").path("id").asText(),
                    draft.path("data").path("version").asLong()));
            assertTrue(acquired.await(5, TimeUnit.SECONDS), "Submit did not acquire the site row lock");

            Future<MvcResult> remove = pool.submit(() -> remove(fixture));
            waitForBlockedSiteLockWaiter();
            release.countDown();

            assertEquals(200, submit.get(10, TimeUnit.SECONDS).getResponse().getStatus());
            assertEquals(200, remove.get(10, TimeUnit.SECONDS).getResponse().getStatus());
        } finally {
            release.countDown();
            pool.shutdownNow();
        }
        assertRemovedWithoutCurrentAssignment(fixture);
        assertEquals("SUBMITTED", jdbcTemplate.queryForObject(
                "select status from daily_site_reports where id = ?::uuid",
                String.class, draft.path("data").path("id").asText()));
    }

    @RepeatedTest(8)
    void removalThenSubmitRejectsSupervisorWithoutCurrentAssignment() throws Exception {
        Fixture fixture = setup("submit-remove-first", true);
        JsonNode draft = objectMapper.readTree(createReport(fixture).getResponse().getContentAsString());
        CountDownLatch acquired = new CountDownLatch(1);
        CountDownLatch release = new CountDownLatch(1);
        holdFirstSiteLock(acquired, release);

        ExecutorService pool = Executors.newFixedThreadPool(2);
        try {
            Future<MvcResult> remove = pool.submit(() -> remove(fixture));
            assertTrue(acquired.await(5, TimeUnit.SECONDS), "Removal did not acquire the site row lock");

            Future<MvcResult> submit = pool.submit(() -> submit(fixture, draft.path("data").path("id").asText(),
                    draft.path("data").path("version").asLong()));
            waitForBlockedSiteLockWaiter();
            release.countDown();

            assertEquals(200, remove.get(10, TimeUnit.SECONDS).getResponse().getStatus());
            int submitStatus = submit.get(10, TimeUnit.SECONDS).getResponse().getStatus();
            assertTrue(submitStatus == 403 || submitStatus == 404, "Unexpected submit status " + submitStatus);
        } finally {
            release.countDown();
            pool.shutdownNow();
        }
        assertRemovedWithoutCurrentAssignment(fixture);
        assertEquals("DRAFT", jdbcTemplate.queryForObject(
                "select status from daily_site_reports where id = ?::uuid",
                String.class, draft.path("data").path("id").asText()));
    }

    private void assertRemovedWithoutCurrentAssignment(Fixture fixture) {
        assertEquals(0, jdbcTemplate.queryForObject(
                "select count(*) from project_members where project_id = ?::uuid and membership_id = ?::uuid",
                Integer.class, fixture.projectId(), fixture.memberId()));
        assertEquals(0, jdbcTemplate.queryForObject(
                """
                select count(*) from site_assignments a
                join sites s on s.id = a.site_id
                where s.project_id = ?::uuid and a.membership_id = ?::uuid and a.ends_at is null
                """,
                Integer.class, fixture.projectId(), fixture.memberId()));
    }

    private void assertNoOrphanCurrentAssignment(Fixture fixture) {
        Integer members = jdbcTemplate.queryForObject(
                "select count(*) from project_members where project_id = ?::uuid and membership_id = ?::uuid",
                Integer.class, fixture.projectId(), fixture.memberId());
        Integer current = jdbcTemplate.queryForObject(
                """
                select count(*) from site_assignments a
                join sites s on s.id = a.site_id
                where s.project_id = ?::uuid and a.membership_id = ?::uuid and a.ends_at is null
                """,
                Integer.class, fixture.projectId(), fixture.memberId());
        assertTrue(members != null && current != null);
        if (members == 0) {
            assertEquals(0, current);
        }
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

    private MvcResult assign(Fixture fixture, String role) throws Exception {
        return mockMvc.perform(post("/api/v1/sites/" + fixture.siteId() + "/assignments")
                        .header("Authorization", "Bearer " + fixture.ownerToken())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"membershipId":"%s","assignment":"%s"}
                                """.formatted(fixture.memberId(), role)))
                .andReturn();
    }

    private MvcResult remove(Fixture fixture) throws Exception {
        return mockMvc.perform(delete("/api/v1/projects/" + fixture.projectId() + "/members/" + fixture.memberId())
                        .header("Authorization", "Bearer " + fixture.ownerToken()))
                .andReturn();
    }

    private MvcResult createReport(Fixture fixture) throws Exception {
        return mockMvc.perform(post("/api/v1/sites/" + fixture.siteId() + "/daily-reports")
                        .header("Authorization", "Bearer " + fixture.memberToken())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"reportDate":"%s","workDone":"Concurrent diary","labourCount":1}
                                """.formatted(fixture.today())))
                .andExpect(status().isOk())
                .andReturn();
    }

    private MvcResult submit(Fixture fixture, String reportId, long version) throws Exception {
        return mockMvc.perform(post("/api/v1/daily-reports/" + reportId + "/submit")
                        .header("Authorization", "Bearer " + fixture.memberToken())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"version":%s}
                                """.formatted(version)))
                .andReturn();
    }

    private Fixture setup(String label, boolean assignedToSite) throws Exception {
        String email = label + "-" + UUID.randomUUID() + "@example.com";
        JsonNode session = bootstrap("Life Lock " + label, "Owner L", email, "ChangeMe_123");
        String owner = session.path("accessToken").asText();
        UUID tenantId = UUID.fromString(session.path("user").path("tenantId").asText());
        String memberEmail = "crew-" + UUID.randomUUID() + "@example.com";
        Membership member = member(tenantId, memberEmail, "Crew", RoleCode.SITE_SUPERVISOR);
        String memberToken = loginToken(memberEmail);
        JsonNode client = objectMapper.readTree(mockMvc.perform(post("/api/v1/clients")
                        .header("Authorization", "Bearer " + owner)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"displayName":"Lock Client %s","status":"ACTIVE"}
                                """.formatted(label)))
                .andExpect(status().isOk())
                .andReturn()
                .getResponse()
                .getContentAsString());
        String clientId = client.path("data").path("id").asText();
        JsonNode project = objectMapper.readTree(mockMvc.perform(post("/api/v1/projects")
                        .header("Authorization", "Bearer " + owner)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"projectNumber":"P-%s","name":"Lock job","clientId":"%s","status":"ACTIVE"}
                                """.formatted(label.substring(0, Math.min(8, label.length())).toUpperCase(), clientId)))
                .andExpect(status().isOk())
                .andReturn()
                .getResponse()
                .getContentAsString());
        String projectId = project.path("data").path("id").asText();
        mockMvc.perform(post("/api/v1/projects/" + projectId + "/members")
                        .header("Authorization", "Bearer " + owner)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"membershipId":"%s","assignment":"SUPERVISOR","primary":false}
                                """.formatted(member.getId())))
                .andExpect(status().isOk());
        JsonNode site = objectMapper.readTree(mockMvc.perform(post("/api/v1/projects/" + projectId + "/sites")
                        .header("Authorization", "Bearer " + owner)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"name":"Yard","siteCode":"YD-1","status":"ACTIVE","city":"Pune","country":"India"}
                                """))
                .andExpect(status().isOk())
                .andReturn()
                .getResponse()
                .getContentAsString());
        String siteId = site.path("data").path("id").asText();
        if (assignedToSite) {
            mockMvc.perform(post("/api/v1/sites/" + siteId + "/assignments")
                            .header("Authorization", "Bearer " + owner)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("""
                                    {"membershipId":"%s","assignment":"SUPERVISOR"}
                                    """.formatted(member.getId())))
                    .andExpect(status().isOk());
        }
        return new Fixture(owner, memberToken, projectId, siteId, member.getId(), companyToday(tenantId));
    }

    private Membership member(UUID tenantId, String email, String name, RoleCode role) {
        Instant now = Instant.now();
        UserAccount user = userAccountRepository.save(new UserAccount(
                UUID.randomUUID(), email, passwordEncoder.encode("ChangeMe_123"), name, null, now));
        return membershipRepository.save(new Membership(
                UUID.randomUUID(), tenantId, user, roleRepository.findByCode(role).orElseThrow(), now));
    }

    private LocalDate companyToday(UUID tenantId) {
        String timezone = jdbcTemplate.queryForObject(
                "select timezone from companies where tenant_id = ?", String.class, tenantId);
        return LocalDate.now(ZoneId.of(timezone));
    }

    private String loginToken(String email) throws Exception {
        return login(email, "ChangeMe_123").path("accessToken").asText();
    }

    private record Fixture(String ownerToken, String memberToken, String projectId, String siteId, UUID memberId,
                           LocalDate today) {
    }
}
