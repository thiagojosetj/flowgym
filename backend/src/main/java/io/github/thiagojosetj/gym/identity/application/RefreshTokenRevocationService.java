package io.github.thiagojosetj.gym.identity.application;

import io.github.thiagojosetj.gym.identity.persistence.RefreshTokenRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.UUID;

/**
 * Commits refresh-token revocations in an independent transaction so security revocations survive
 * when the caller throws 401 and rolls back the outer transaction.
 */
@Service
public class RefreshTokenRevocationService {

    private final RefreshTokenRepository refreshTokenRepository;

    public RefreshTokenRevocationService(RefreshTokenRepository refreshTokenRepository) {
        this.refreshTokenRepository = refreshTokenRepository;
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void revokeFamily(UUID familyId, Instant now) {
        refreshTokenRepository.revokeFamily(familyId, now);
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void revokeSingle(UUID tokenId, Instant now) {
        refreshTokenRepository.findById(tokenId).ifPresent(token -> {
            if (!token.isRevoked()) {
                token.revoke(now);
                refreshTokenRepository.save(token);
            }
        });
    }
}
