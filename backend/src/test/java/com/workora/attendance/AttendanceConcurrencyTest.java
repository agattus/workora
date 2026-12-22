package com.workora.attendance;

import com.fasterxml.jackson.databind.JsonNode;
import com.workora.WorkoraIntegrationTest;
import com.workora.sites.service.SiteRowLockGate;
import org.junit.jupiter.api.AfterEach;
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
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.reset;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class AttendanceConcurrencyTest extends WorkoraIntegrationTest {

    @MockitoSpyBean
    private SiteRowLockGate siteRowLockGate;

    @AfterEach
    void resetSiteLockSpy() {
        reset(siteRowLockGate);
    }

    @Test
    void concurrentCreatesForTheSameDateYieldOneConflict() throws Exception {
        Fixture fixture = setup("dup-att");
        ExecutorService pool = Executors.newFixedThreadPool(2);
        try {
            Future<MvcResult> first = pool.submit(() -> createSheet(fixture, fixture.today()));
            Future<MvcResult> second = pool.submit(() -> createSheet(fixture, fixture.today()));
            int a = first.get(10, TimeUnit.SECONDS).getResponse().getStatus();
            int b = second.get(10, TimeUnit.SECONDS).getResponse().getStatus();
            assertTrue((a == 200 && b == 409) || (a == 409 && b == 200),
                    "Expected one success and one duplicate-date conflict, got " + a + " and " + b);
            AtomicInteger conflicts = new AtomicInteger();
            if (a == 409) {
                assertEquals("DUPLICATE_ATTENDANCE_DATE", objectMapper.readTree(first.get().getResponse().getContentAsString())
                        .path("error").path("code").asText());
                conflicts.incrementAndGet();
            }
            if (b == 409) {
                assertEquals("DUPLICATE_ATTENDANCE_DATE", objectMapper.readTree(second.get().getResponse().getContentAsString())
                        .path("error").path("code").asText());
                conflicts.incrementAndGet();
            }
            assertEquals(1, conflicts.get());
        } finally {
            pool.shutdownNow();
        }
        assertEquals(1, jdbcTemplate.queryForObject(
                "select count(*) from attendance_sheets where site_id = ?::uuid", Integer.class, fixture.siteId()));
    }

    @Test
    void completionThenCreateReturnsSiteClosed() throws Exception {
        Fixture fixture = setup("close-att");
        CountDownLatch acquired = new CountDownLatch(1);
        CountDownLatch release = new CountDownLatch(1);
        holdFirstSiteLock(acquired, release);

        ExecutorService pool = Executors.newFixedThreadPool(2);
        try {
            Future<MvcResult> complete = pool.submit(() -> complete(fixture));
            assertTrue(acquired.await(5, TimeUnit.SECONDS), "Completion did not acquire the site row lock");

            Future<MvcResult> create = pool.submit(() -> createSheet(fixture, fixture.today()));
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
                "select count(*) from attendance_sheets where site_id = ?::uuid", Integer.class, fixture.siteId()));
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

    private MvcResult createSheet(Fixture fixture, LocalDate date) throws Exception {
        return mockMvc.perform(post("/api/v1/sites/" + fixture.siteId() + "/attendance")
                        .header("Authorization", "Bearer " + fixture.ownerToken())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"attendanceDate":"%s","entries":[]}
                                """.formatted(date)))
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
        JsonNode session = bootstrap("Lock Attend " + label, "Owner A", email, "ChangeMe_123");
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

    private record Fixture(String ownerToken, String siteId, long version, LocalDate today) {
    }
}
