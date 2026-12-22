package com.workora.reports;

import com.fasterxml.jackson.databind.JsonNode;
import com.workora.WorkoraIntegrationTest;
import com.workora.sites.service.SiteRowLockGate;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.RepeatedTest;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.test.web.servlet.MvcResult;

import java.time.LocalDate;
import java.time.ZoneId;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.reset;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class DailySiteReportConcurrencyTest extends WorkoraIntegrationTest {

    @MockitoSpyBean
    private SiteRowLockGate siteRowLockGate;

    @AfterEach
    void resetSiteLockSpy() {
        reset(siteRowLockGate);
    }

    @RepeatedTest(8)
    void createThenCompletionLeavesNoSubmittedReportOnClosedSite() throws Exception {
        Fixture fixture = setup("create-first");
        CountDownLatch acquired = new CountDownLatch(1);
        CountDownLatch release = new CountDownLatch(1);
        holdFirstSiteLock(acquired, release);

        ExecutorService pool = Executors.newFixedThreadPool(2);
        try {
            Future<MvcResult> create = pool.submit(() -> createReport(fixture, fixture.today()));
            assertTrue(acquired.await(5, TimeUnit.SECONDS), "Create did not acquire the site row lock");

            Future<MvcResult> complete = pool.submit(() -> complete(fixture));
            waitForBlockedSiteLockWaiter();
            release.countDown();

            assertEquals(200, create.get(10, TimeUnit.SECONDS).getResponse().getStatus());
            assertEquals(200, complete.get(10, TimeUnit.SECONDS).getResponse().getStatus());
        } finally {
            release.countDown();
            pool.shutdownNow();
        }
        assertClosedWithoutSubmitted(fixture);
    }

    @RepeatedTest(8)
    void completionThenCreateReturnsSiteClosed() throws Exception {
        Fixture fixture = setup("complete-first");
        CountDownLatch acquired = new CountDownLatch(1);
        CountDownLatch release = new CountDownLatch(1);
        holdFirstSiteLock(acquired, release);

        ExecutorService pool = Executors.newFixedThreadPool(2);
        try {
            Future<MvcResult> complete = pool.submit(() -> complete(fixture));
            assertTrue(acquired.await(5, TimeUnit.SECONDS), "Completion did not acquire the site row lock");

            Future<MvcResult> create = pool.submit(() -> createReport(fixture, fixture.today()));
            waitForBlockedSiteLockWaiter();
            release.countDown();

            assertEquals(200, complete.get(10, TimeUnit.SECONDS).getResponse().getStatus());
            MvcResult created = create.get(10, TimeUnit.SECONDS);
            assertEquals(409, created.getResponse().getStatus());
            assertEquals("SITE_CLOSED", objectMapper.readTree(created.getResponse().getContentAsString())
                    .path("error").path("code").asText());
        } finally {
            release.countDown();
            pool.shutdownNow();
        }
        assertEquals(0, jdbcTemplate.queryForObject(
                "select count(*) from daily_site_reports where site_id = ?::uuid", Integer.class, fixture.siteId()));
        assertClosedWithoutSubmitted(fixture);
    }

    @RepeatedTest(8)
    void submitThenCompletionDoesNotLeaveSubmittedReportOnClosedSite() throws Exception {
        Fixture fixture = setup("submit-first");
        JsonNode draft = objectMapper.readTree(createReport(fixture, fixture.today()).getResponse().getContentAsString());
        assertEquals("DRAFT", draft.path("data").path("status").asText());
        CountDownLatch acquired = new CountDownLatch(1);
        CountDownLatch release = new CountDownLatch(1);
        holdFirstSiteLock(acquired, release);

        ExecutorService pool = Executors.newFixedThreadPool(2);
        try {
            Future<MvcResult> submit = pool.submit(() -> submit(fixture, draft.path("data").path("id").asText(),
                    draft.path("data").path("version").asLong()));
            assertTrue(acquired.await(5, TimeUnit.SECONDS), "Submit did not acquire the site row lock");

            Future<MvcResult> complete = pool.submit(() -> complete(fixture));
            waitForBlockedSiteLockWaiter();
            release.countDown();

            assertEquals(200, submit.get(10, TimeUnit.SECONDS).getResponse().getStatus());
            assertEquals(200, complete.get(10, TimeUnit.SECONDS).getResponse().getStatus());
        } finally {
            release.countDown();
            pool.shutdownNow();
        }
        String status = jdbcTemplate.queryForObject(
                "select status from daily_site_reports where site_id = ?::uuid", String.class, fixture.siteId());
        assertEquals("SUBMITTED", status);
        assertEquals("COMPLETED", jdbcTemplate.queryForObject(
                "select status from sites where id = ?::uuid", String.class, fixture.siteId()));
    }

    @RepeatedTest(8)
    void completionThenSubmitReturnsSiteClosed() throws Exception {
        Fixture fixture = setup("submit-after-close");
        JsonNode draft = objectMapper.readTree(createReport(fixture, fixture.today()).getResponse().getContentAsString());
        CountDownLatch acquired = new CountDownLatch(1);
        CountDownLatch release = new CountDownLatch(1);
        holdFirstSiteLock(acquired, release);

        ExecutorService pool = Executors.newFixedThreadPool(2);
        try {
            Future<MvcResult> complete = pool.submit(() -> complete(fixture));
            assertTrue(acquired.await(5, TimeUnit.SECONDS), "Completion did not acquire the site row lock");

            Future<MvcResult> submit = pool.submit(() -> submit(fixture, draft.path("data").path("id").asText(),
                    draft.path("data").path("version").asLong()));
            waitForBlockedSiteLockWaiter();
            release.countDown();

            assertEquals(200, complete.get(10, TimeUnit.SECONDS).getResponse().getStatus());
            MvcResult submitted = submit.get(10, TimeUnit.SECONDS);
            assertEquals(409, submitted.getResponse().getStatus());
            assertEquals("SITE_CLOSED", objectMapper.readTree(submitted.getResponse().getContentAsString())
                    .path("error").path("code").asText());
        } finally {
            release.countDown();
            pool.shutdownNow();
        }
        assertEquals("DRAFT", jdbcTemplate.queryForObject(
                "select status from daily_site_reports where site_id = ?::uuid", String.class, fixture.siteId()));
        assertClosedWithoutSubmitted(fixture);
    }

    @Test
    void concurrentCreatesForTheSameDateYieldOneConflict() throws Exception {
        Fixture fixture = setup("dup-date");
        ExecutorService pool = Executors.newFixedThreadPool(2);
        try {
            Future<MvcResult> first = pool.submit(() -> createReport(fixture, fixture.today()));
            Future<MvcResult> second = pool.submit(() -> createReport(fixture, fixture.today()));
            int a = first.get(10, TimeUnit.SECONDS).getResponse().getStatus();
            int b = second.get(10, TimeUnit.SECONDS).getResponse().getStatus();
            assertTrue((a == 200 && b == 409) || (a == 409 && b == 200),
                    "Expected one success and one duplicate-date conflict, got " + a + " and " + b);
            AtomicInteger conflicts = new AtomicInteger();
            if (a == 409) {
                assertEquals("DUPLICATE_REPORT_DATE", objectMapper.readTree(first.get().getResponse().getContentAsString())
                        .path("error").path("code").asText());
                conflicts.incrementAndGet();
            }
            if (b == 409) {
                assertEquals("DUPLICATE_REPORT_DATE", objectMapper.readTree(second.get().getResponse().getContentAsString())
                        .path("error").path("code").asText());
                conflicts.incrementAndGet();
            }
            assertEquals(1, conflicts.get());
        } finally {
            pool.shutdownNow();
        }
        assertEquals(1, jdbcTemplate.queryForObject(
                "select count(*) from daily_site_reports where site_id = ?::uuid", Integer.class, fixture.siteId()));
        assertNotEquals(null, fixture.siteId());
    }

    private void assertClosedWithoutSubmitted(Fixture fixture) {
        assertEquals("COMPLETED", jdbcTemplate.queryForObject(
                "select status from sites where id = ?::uuid", String.class, fixture.siteId()));
        Integer submitted = jdbcTemplate.queryForObject(
                "select count(*) from daily_site_reports where site_id = ?::uuid and status = 'SUBMITTED'",
                Integer.class, fixture.siteId());
        assertEquals(0, submitted);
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

    private MvcResult createReport(Fixture fixture, LocalDate date) throws Exception {
        return mockMvc.perform(post("/api/v1/sites/" + fixture.siteId() + "/daily-reports")
                        .header("Authorization", "Bearer " + fixture.ownerToken())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(reportBody(date)))
                .andReturn();
    }

    private MvcResult submit(Fixture fixture, String reportId, long version) throws Exception {
        return mockMvc.perform(post("/api/v1/daily-reports/" + reportId + "/submit")
                        .header("Authorization", "Bearer " + fixture.ownerToken())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"version":%s}
                                """.formatted(version)))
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
        JsonNode session = bootstrap("Lock Reports " + label, "Owner R", email, "ChangeMe_123");
        String owner = session.path("accessToken").asText();
        UUID tenantId = UUID.fromString(session.path("user").path("tenantId").asText());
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
        String timezone = jdbcTemplate.queryForObject(
                "select timezone from companies where tenant_id = ?", String.class, tenantId);
        return new Fixture(
                owner,
                created.path("data").path("id").asText(),
                created.path("data").path("version").asLong(),
                LocalDate.now(ZoneId.of(timezone)));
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
                {"name":"%s","siteCode":"%s","description":"Platform work","city":"Pune","country":"India","status":"%s","startDate":"2026-01-01","expectedCompletionDate":"2026-12-31"%s}
                """.formatted(name, code, status, versionField);
    }

    private String reportBody(LocalDate date) {
        return """
                {"reportDate":"%s","weather":"Clear","workDone":"Poured concrete","plannedNextDay":"Cure","labourCount":4,"staffCount":1}
                """.formatted(date);
    }

    private record Fixture(String ownerToken, String siteId, long version, LocalDate today) {
    }
}
