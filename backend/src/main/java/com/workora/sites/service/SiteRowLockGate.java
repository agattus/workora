package com.workora.sites.service;

import org.springframework.stereotype.Component;

import java.util.UUID;

/**
 * Production no-op. Tests replace this with latches so a second transaction
 * can be observed waiting on the site row lock.
 */
@Component
public class SiteRowLockGate {

    public void afterAcquired(UUID siteId) {
    }
}
