package com.workora.tenders.service;

import org.springframework.stereotype.Component;

import java.util.UUID;

/**
 * Production no-op. Tests replace this with latches so a second transaction
 * can be observed waiting on the tender row lock.
 */
@Component
public class TenderRowLockGate {

    public void afterAcquired(UUID tenderId) {
    }
}
