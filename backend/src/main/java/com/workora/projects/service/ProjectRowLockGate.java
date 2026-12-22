package com.workora.projects.service;

import org.springframework.stereotype.Component;

import java.util.UUID;

/**
 * Production no-op. Tests replace this with latches so a second transaction
 * can be observed waiting on the project row lock.
 */
@Component
public class ProjectRowLockGate {

    public void afterAcquired(UUID projectId) {
    }
}
