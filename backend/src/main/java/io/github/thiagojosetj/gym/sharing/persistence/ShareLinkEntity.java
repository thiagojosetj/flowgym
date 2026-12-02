package io.github.thiagojosetj.gym.sharing.persistence;

import io.github.thiagojosetj.gym.sharing.domain.ShareKind;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "share_link")
public class ShareLinkEntity {

    @Id
    @Column(name = "id", nullable = false, updatable = false)
    private UUID id;

    @Column(name = "owner_user_id", nullable = false, updatable = false)
    private UUID ownerUserId;

    @Enumerated(EnumType.STRING)
    @Column(name = "kind", nullable = false, updatable = false)
    private ShareKind kind;

    @Column(name = "source_id", nullable = false, updatable = false)
    private String sourceId;

    @Column(name = "title", nullable = false, updatable = false)
    private String title;

    @Column(name = "share_code", nullable = false, updatable = false, unique = true)
    private String shareCode;

    @Column(name = "share_token", nullable = false, updatable = false, unique = true)
    private String shareToken;

    @Column(name = "include_planned_weights", nullable = false, updatable = false)
    private boolean includePlannedWeights;

    @Column(name = "include_notes", nullable = false, updatable = false)
    private boolean includeNotes;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "snapshot", nullable = false, updatable = false, columnDefinition = "jsonb")
    private String snapshot;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "expires_at", updatable = false)
    private Instant expiresAt;

    @Column(name = "revoked_at")
    private Instant revokedAt;

    protected ShareLinkEntity() {
    }

    public ShareLinkEntity(
            UUID id,
            UUID ownerUserId,
            ShareKind kind,
            String sourceId,
            String title,
            String shareCode,
            String shareToken,
            boolean includePlannedWeights,
            boolean includeNotes,
            String snapshot,
            Instant createdAt,
            Instant expiresAt) {
        this.id = id;
        this.ownerUserId = ownerUserId;
        this.kind = kind;
        this.sourceId = sourceId;
        this.title = title;
        this.shareCode = shareCode;
        this.shareToken = shareToken;
        this.includePlannedWeights = includePlannedWeights;
        this.includeNotes = includeNotes;
        this.snapshot = snapshot;
        this.createdAt = createdAt;
        this.expiresAt = expiresAt;
    }

    public UUID getId() {
        return id;
    }

    public UUID getOwnerUserId() {
        return ownerUserId;
    }

    public ShareKind getKind() {
        return kind;
    }

    public String getSourceId() {
        return sourceId;
    }

    public String getTitle() {
        return title;
    }

    public String getShareCode() {
        return shareCode;
    }

    public String getShareToken() {
        return shareToken;
    }

    public boolean isIncludePlannedWeights() {
        return includePlannedWeights;
    }

    public boolean isIncludeNotes() {
        return includeNotes;
    }

    public String getSnapshot() {
        return snapshot;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Instant getExpiresAt() {
        return expiresAt;
    }

    public Instant getRevokedAt() {
        return revokedAt;
    }

    public void revoke(Instant revokedAt) {
        if (this.revokedAt == null) {
            this.revokedAt = revokedAt;
        }
    }
}
