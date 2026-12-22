package com.workora.tenders;

import com.fasterxml.jackson.databind.JsonNode;
import com.workora.WorkoraIntegrationTest;
import com.workora.tenders.service.TenderRowLockGate;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.RepeatedTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.test.web.servlet.MvcResult;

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
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class TenderConcurrencyTest extends WorkoraIntegrationTest {

    @MockitoSpyBean
    private TenderRowLockGate tenderRowLockGate;

    @AfterEach
    void resetTenderLockSpy() {
        reset(tenderRowLockGate);
    }

    @RepeatedTest(8)
    void awardHoldingLockBlocksRequirementCreateUntilClosed() throws Exception {
        Fixture fixture = setupSubmitted();
        CountDownLatch acquired = new CountDownLatch(1);
        CountDownLatch release = new CountDownLatch(1);
        holdFirstTenderLock(acquired, release);

        ExecutorService pool = Executors.newFixedThreadPool(2);
        try {
            Future<MvcResult> award = pool.submit(() -> postStatus(fixture, "AWARDED", false, "Lowest evaluated bid"));
            assertTrue(acquired.await(5, TimeUnit.SECONDS), "Award did not acquire the tender row lock");

            Future<MvcResult> create = pool.submit(() -> createRequirement(fixture));
            waitForBlockedTenderLockWaiter();
            release.countDown();

            assertEquals(200, award.get(15, TimeUnit.SECONDS).getResponse().getStatus());
            assertEquals(409, create.get(15, TimeUnit.SECONDS).getResponse().getStatus());
        } finally {
            release.countDown();
            pool.shutdownNow();
        }
        assertEquals(0, requirementCount(fixture));
        assertEquals("AWARDED", tenderStatus(fixture));
    }

    @RepeatedTest(8)
    void requirementHoldingLockCommitsBeforeAward() throws Exception {
        Fixture fixture = setupSubmitted();
        CountDownLatch acquired = new CountDownLatch(1);
        CountDownLatch release = new CountDownLatch(1);
        holdFirstTenderLock(acquired, release);

        ExecutorService pool = Executors.newFixedThreadPool(2);
        try {
            Future<MvcResult> create = pool.submit(() -> createRequirement(fixture));
            assertTrue(acquired.await(5, TimeUnit.SECONDS), "Requirement create did not acquire the tender row lock");

            Future<MvcResult> award = pool.submit(() -> postStatus(fixture, "AWARDED", false, "Lowest evaluated bid"));
            waitForBlockedTenderLockWaiter();
            release.countDown();

            assertEquals(200, create.get(15, TimeUnit.SECONDS).getResponse().getStatus());
            assertEquals(200, award.get(15, TimeUnit.SECONDS).getResponse().getStatus());
        } finally {
            release.countDown();
            pool.shutdownNow();
        }
        assertEquals(1, requirementCount(fixture));
        assertEquals("AWARDED", tenderStatus(fixture));
    }

    @RepeatedTest(8)
    void concurrentStatusTransitionsWithSameVersionExactlyOneWins() throws Exception {
        Fixture fixture = setupDraft();
        CountDownLatch start = new CountDownLatch(1);

        ExecutorService pool = Executors.newFixedThreadPool(2);
        MvcResult reviewResult;
        MvcResult cancelResult;
        try {
            Future<MvcResult> review = pool.submit(() -> {
                start.await();
                return postStatus(fixture, "UNDER_REVIEW", false, null);
            });
            Future<MvcResult> cancel = pool.submit(() -> {
                start.await();
                return postStatus(fixture, "CANCELLED", false, "Duplicate notice");
            });
            start.countDown();
            reviewResult = review.get(15, TimeUnit.SECONDS);
            cancelResult = cancel.get(15, TimeUnit.SECONDS);
        } finally {
            pool.shutdownNow();
        }

        int reviewStatus = reviewResult.getResponse().getStatus();
        int cancelStatus = cancelResult.getResponse().getStatus();
        assertTrue((reviewStatus == 200 && cancelStatus == 409) || (reviewStatus == 409 && cancelStatus == 200),
                "Expected exactly one winner, review=" + reviewStatus + " cancel=" + cancelStatus);

        MvcResult winner = reviewStatus == 200 ? reviewResult : cancelResult;
        MvcResult loser = reviewStatus == 200 ? cancelResult : reviewResult;
        JsonNode winnerBody = objectMapper.readTree(winner.getResponse().getContentAsString());
        JsonNode loserBody = objectMapper.readTree(loser.getResponse().getContentAsString());
        assertEquals("STALE_VERSION", loserBody.path("error").path("code").asText());
        assertEquals(winnerBody.path("data").path("status").asText(), tenderStatus(fixture));
        assertEquals(2, jdbcTemplate.queryForObject(
                "select count(*) from tender_status_history where tender_id = ?::uuid",
                Integer.class, fixture.tenderId()));
    }

    private void holdFirstTenderLock(CountDownLatch acquired, CountDownLatch release) {
        AtomicBoolean first = new AtomicBoolean(true);
        doAnswer(invocation -> {
            if (first.compareAndSet(true, false)) {
                acquired.countDown();
                if (!release.await(10, TimeUnit.SECONDS)) {
                    throw new IllegalStateException("Timed out holding the tender row lock");
                }
            }
            return null;
        }).when(tenderRowLockGate).afterAcquired(any());
    }

    private void waitForBlockedTenderLockWaiter() throws InterruptedException {
        for (int attempt = 0; attempt < 100; attempt++) {
            Integer waiters = jdbcTemplate.queryForObject(
                    """
                    select count(*)
                    from pg_stat_activity
                    where wait_event_type = 'Lock'
                      and query ilike '%from tenders%'
                    """, Integer.class);
            if (waiters != null && waiters >= 1) {
                return;
            }
            Thread.sleep(20);
        }
        throw new IllegalStateException("Second request did not wait on the tender row lock");
    }

    private MvcResult postStatus(Fixture fixture, String status, boolean reopen, String reason) throws Exception {
        String reasonField = reason == null ? "" : ",\"reason\":\"" + reason + "\"";
        return mockMvc.perform(post("/api/v1/tenders/" + fixture.tenderId() + "/status")
                        .header("Authorization", "Bearer " + fixture.ownerToken())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"status":"%s","reopen":%s,"version":%s%s}
                                """.formatted(status, reopen, fixture.version(), reasonField)))
                .andReturn();
    }

    private MvcResult createRequirement(Fixture fixture) throws Exception {
        return mockMvc.perform(post("/api/v1/tenders/" + fixture.tenderId() + "/requirements")
                        .header("Authorization", "Bearer " + fixture.ownerToken())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"title":"Turnover certificate","category":"FINANCIAL_TURNOVER"}
                                """))
                .andReturn();
    }

    private JsonNode transition(Fixture fixture, String status, boolean reopen, String reason, long version)
            throws Exception {
        String reasonField = reason == null ? "" : ",\"reason\":\"" + reason + "\"";
        return objectMapper.readTree(mockMvc.perform(post("/api/v1/tenders/" + fixture.tenderId() + "/status")
                        .header("Authorization", "Bearer " + fixture.ownerToken())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"status":"%s","reopen":%s,"version":%s%s}
                                """.formatted(status, reopen, version, reasonField)))
                .andExpect(status().isOk())
                .andReturn()
                .getResponse()
                .getContentAsString());
    }

    private Integer requirementCount(Fixture fixture) {
        return jdbcTemplate.queryForObject(
                "select count(*) from tender_requirements where tender_id = ?::uuid",
                Integer.class, fixture.tenderId());
    }

    private String tenderStatus(Fixture fixture) {
        return jdbcTemplate.queryForObject(
                "select status from tenders where id = ?::uuid", String.class, fixture.tenderId());
    }

    private Fixture setupDraft() throws Exception {
        String email = "tender-concurrency-" + UUID.randomUUID() + "@example.com";
        JsonNode session = bootstrap("Concurrency Co", "Owner C", email, "ChangeMe_123");
        String owner = session.path("accessToken").asText();
        JsonNode created = objectMapper.readTree(mockMvc.perform(post("/api/v1/tenders")
                        .header("Authorization", "Bearer " + owner)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"tenderReference":"NIT-C1","title":"Concurrent package","tenderType":"OPEN"}
                                """))
                .andExpect(status().isOk())
                .andReturn()
                .getResponse()
                .getContentAsString());
        return new Fixture(owner, created.path("data").path("id").asText(),
                created.path("data").path("version").asLong());
    }

    private Fixture setupSubmitted() throws Exception {
        Fixture draft = setupDraft();
        long version = draft.version();
        version = transition(draft, "UNDER_REVIEW", false, null, version).path("data").path("version").asLong();
        version = transition(draft, "READY_TO_SUBMIT", false, null, version).path("data").path("version").asLong();
        version = transition(draft, "SUBMITTED", false, null, version).path("data").path("version").asLong();
        return new Fixture(draft.ownerToken(), draft.tenderId(), version);
    }

    private record Fixture(String ownerToken, String tenderId, long version) {
    }
}
