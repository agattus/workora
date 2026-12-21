package com.workora.documents.service;

import com.workora.common.config.WorkoraProperties;
import com.workora.common.exception.ApiException;
import org.springframework.stereotype.Component;

import java.time.Instant;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Semaphore;

@Component
public class DocumentUploadLimiter {

    private final WorkoraProperties properties;
    private final Semaphore jvmSlots;
    private final Map<UUID, Semaphore> membershipSlots = new ConcurrentHashMap<>();
    private final Map<UUID, Deque<Long>> hits = new ConcurrentHashMap<>();

    public DocumentUploadLimiter(WorkoraProperties properties) {
        this.properties = properties;
        this.jvmSlots = new Semaphore(Math.max(1, properties.getDocuments().getMaxConcurrentJvm()));
    }

    public AutoCloseable acquire(UUID membershipId) {
        enforceRate(membershipId);
        Semaphore memberSlots = membershipSlots.computeIfAbsent(membershipId,
                ignored -> new Semaphore(Math.max(1, properties.getDocuments().getMaxConcurrentPerMembership())));
        if (!memberSlots.tryAcquire()) {
            throw ApiException.tooManyRequests("UPLOAD_BUSY", "Wait for an in-progress upload to finish");
        }
        if (!jvmSlots.tryAcquire()) {
            memberSlots.release();
            throw ApiException.tooManyRequests("UPLOAD_BUSY", "The server is busy with other uploads. Try again shortly.");
        }
        return () -> {
            jvmSlots.release();
            memberSlots.release();
        };
    }

    private void enforceRate(UUID membershipId) {
        long now = Instant.now().toEpochMilli();
        long windowStart = now - 60_000;
        Deque<Long> timestamps = hits.computeIfAbsent(membershipId, ignored -> new ArrayDeque<>());
        synchronized (timestamps) {
            while (!timestamps.isEmpty() && timestamps.peekFirst() < windowStart) {
                timestamps.removeFirst();
            }
            if (timestamps.size() >= properties.getRateLimit().getDocumentUploadsPerMinute()) {
                throw ApiException.tooManyRequests("Too many document uploads. Try again shortly.");
            }
            timestamps.addLast(now);
        }
    }
}
