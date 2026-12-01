package io.github.thiagojosetj.gym.identity.persistence;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "app_user")
public class AppUserEntity {

    @Id
    @Column(name = "id", nullable = false, updatable = false)
    private UUID id;

    @Column(name = "email", nullable = false)
    private String email;

    @Column(name = "email_normalized", nullable = false, unique = true)
    private String emailNormalized;

    @Column(name = "email_verified", nullable = false)
    private boolean emailVerified;

    @Column(name = "email_verified_at")
    private Instant emailVerifiedAt;

    @Column(name = "display_name")
    private String displayName;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    @Column(name = "deleted_at")
    private Instant deletedAt;

    protected AppUserEntity() {
    }

    public AppUserEntity(
            UUID id,
            String email,
            String emailNormalized,
            boolean emailVerified,
            Instant emailVerifiedAt,
            String displayName,
            Instant createdAt,
            Instant updatedAt) {
        this.id = id;
        this.email = email;
        this.emailNormalized = emailNormalized;
        this.emailVerified = emailVerified;
        this.emailVerifiedAt = emailVerifiedAt;
        this.displayName = displayName;
        this.createdAt = createdAt;
        this.updatedAt = updatedAt;
    }

    public UUID getId() {
        return id;
    }

    public String getEmail() {
        return email;
    }

    public String getEmailNormalized() {
        return emailNormalized;
    }

    public boolean isEmailVerified() {
        return emailVerified;
    }

    public Instant getEmailVerifiedAt() {
        return emailVerifiedAt;
    }

    public String getDisplayName() {
        return displayName;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }

    public Instant getDeletedAt() {
        return deletedAt;
    }

    public void markEmailVerified(Instant now) {
        if (!this.emailVerified) {
            this.emailVerified = true;
            this.emailVerifiedAt = now;
            this.updatedAt = now;
        }
    }

    public void setDisplayNameIfMissing(String candidate, Instant now) {
        if ((this.displayName == null || this.displayName.isBlank())
                && candidate != null
                && !candidate.isBlank()) {
            this.displayName = candidate.trim();
            this.updatedAt = now;
        }
    }
}
