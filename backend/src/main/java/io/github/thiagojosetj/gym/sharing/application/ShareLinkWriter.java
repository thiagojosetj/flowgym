package io.github.thiagojosetj.gym.sharing.application;

import io.github.thiagojosetj.gym.sharing.persistence.ShareLinkEntity;
import io.github.thiagojosetj.gym.sharing.persistence.ShareLinkRepository;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/**
 * Isolates {@link ShareLinkRepository#saveAndFlush} in its own transaction so a unique
 * {@code share_code} collision does not mark the caller's outer transaction rollback-only
 * ({@code 25P02}) during retry.
 */
@Component
public class ShareLinkWriter {

    private final ShareLinkRepository repository;

    public ShareLinkWriter(ShareLinkRepository repository) {
        this.repository = repository;
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public ShareLinkEntity saveAndFlushInNewTransaction(ShareLinkEntity entity) {
        return repository.saveAndFlush(entity);
    }
}
