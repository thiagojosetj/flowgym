package io.github.thiagojosetj.gym.identity.persistence;

import io.github.thiagojosetj.gym.identity.domain.AuthProvider;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "user_credential")
public class UserCredentialEntity {

    @Id
    @Column(name = "id", nullable = false, updatable = false)
    private UUID id;

    @Column(name = "user_id", nullable = false, updatable = false)
    private UUID userId;

    @Enumerated(EnumType.STRING)
    @Column(name = "provider", nullable = false, updatable = false)
    private AuthProvider provider;

    @Column(name = "provider_subject")
    private String providerSubject;

    @Column(name = "password_hash")
    private String passwordHash;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected UserCredentialEntity() {
    }

    public static UserCredentialEntity password(
            UUID id,
            UUID userId,
            String passwordHash,
            Instant now) {
        UserCredentialEntity entity = new UserCredentialEntity();
        entity.id = id;
        entity.userId = userId;
        entity.provider = AuthProvider.PASSWORD;
        entity.passwordHash = passwordHash;
        entity.createdAt = now;
        entity.updatedAt = now;
        return entity;
    }

    public static UserCredentialEntity google(
            UUID id,
            UUID userId,
            String subject,
            Instant now) {
        UserCredentialEntity entity = new UserCredentialEntity();
        entity.id = id;
        entity.userId = userId;
        entity.provider = AuthProvider.GOOGLE;
        entity.providerSubject = subject;
        entity.createdAt = now;
        entity.updatedAt = now;
        return entity;
    }

    public UUID getId() {
        return id;
    }

    public UUID getUserId() {
        return userId;
    }

    public AuthProvider getProvider() {
        return provider;
    }

    public String getProviderSubject() {
        return providerSubject;
    }

    public String getPasswordHash() {
        return passwordHash;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }

    public void updatePasswordHash(String newHash, Instant now) {
        this.passwordHash = newHash;
        this.updatedAt = now;
    }
}
