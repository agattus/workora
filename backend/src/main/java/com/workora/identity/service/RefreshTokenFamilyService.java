package com.workora.identity.service;

import com.workora.identity.repo.RefreshTokenRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.UUID;

@Service
public class RefreshTokenFamilyService {

    private final RefreshTokenRepository refreshTokenRepository;

    public RefreshTokenFamilyService(RefreshTokenRepository refreshTokenRepository) {
        this.refreshTokenRepository = refreshTokenRepository;
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void revokeFamily(UUID familyId, Instant now) {
        refreshTokenRepository.revokeFamily(familyId, now);
    }
}
