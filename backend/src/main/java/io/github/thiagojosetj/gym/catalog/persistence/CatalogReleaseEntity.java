package io.github.thiagojosetj.gym.catalog.persistence;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.time.Instant;

@Entity
@Table(name = "catalog_release")
public class CatalogReleaseEntity {

    @Id
    @Column(name = "version", nullable = false, updatable = false)
    private Integer version;

    @Column(name = "checksum", nullable = false)
    private String checksum;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "payload", nullable = false, columnDefinition = "jsonb")
    private String payload;

    @Column(name = "published_at", nullable = false, updatable = false)
    private Instant publishedAt;

    protected CatalogReleaseEntity() {
    }

    public CatalogReleaseEntity(Integer version, String checksum, String payload, Instant publishedAt) {
        this.version = version;
        this.checksum = checksum;
        this.payload = payload;
        this.publishedAt = publishedAt;
    }

    public Integer getVersion() {
        return version;
    }

    public String getChecksum() {
        return checksum;
    }

    public String getPayload() {
        return payload;
    }

    public Instant getPublishedAt() {
        return publishedAt;
    }
}
