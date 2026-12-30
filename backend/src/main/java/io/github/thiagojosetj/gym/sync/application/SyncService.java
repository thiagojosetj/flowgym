package io.github.thiagojosetj.gym.sync.application;

import io.github.thiagojosetj.gym.identity.persistence.AppUserRepository;
import io.github.thiagojosetj.gym.shared.domain.DomainException;
import io.github.thiagojosetj.gym.sync.domain.SyncEntityType;
import io.github.thiagojosetj.gym.sync.domain.SyncPushStatus;
import io.github.thiagojosetj.gym.sync.persistence.ChangeLogEntity;
import io.github.thiagojosetj.gym.sync.persistence.ChangeLogRepository;
import io.github.thiagojosetj.gym.sync.persistence.SyncAggregateEntity;
import io.github.thiagojosetj.gym.sync.persistence.SyncAggregateId;
import io.github.thiagojosetj.gym.sync.persistence.SyncAggregateRepository;
import io.github.thiagojosetj.gym.sync.persistence.SyncEventEntity;
import io.github.thiagojosetj.gym.sync.persistence.SyncEventId;
import io.github.thiagojosetj.gym.sync.persistence.SyncEventRepository;
import io.github.thiagojosetj.gym.sync.persistence.SyncUserRetentionEntity;
import io.github.thiagojosetj.gym.sync.persistence.SyncUserRetentionRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Push/pull synchronization engine (docs/SYNC.md §5, §6, §9).
 *
 * <p>Never logs payload contents (weights, body measurements, notes); logs only entity types, ids,
 * and aggregate counts.
 */
@Service
public class SyncService {

    private static final Logger log = LoggerFactory.getLogger(SyncService.class);

    private final AppUserRepository appUserRepository;
    private final SyncAggregateRepository aggregateRepository;
    private final SyncEventRepository eventRepository;
    private final ChangeLogRepository changeLogRepository;
    private final SyncUserRetentionRepository retentionRepository;
    private final SyncProperties properties;
    private final ObjectMapper objectMapper;
    private final Clock clock;

    public SyncService(
            AppUserRepository appUserRepository,
            SyncAggregateRepository aggregateRepository,
            SyncEventRepository eventRepository,
            ChangeLogRepository changeLogRepository,
            SyncUserRetentionRepository retentionRepository,
            SyncProperties properties,
            ObjectMapper objectMapper,
            Clock clock) {
        this.appUserRepository = appUserRepository;
        this.aggregateRepository = aggregateRepository;
        this.eventRepository = eventRepository;
        this.changeLogRepository = changeLogRepository;
        this.retentionRepository = retentionRepository;
        this.properties = properties;
        this.objectMapper = objectMapper;
        this.clock = clock;
    }

    @Transactional
    public List<PushItemResult> push(UUID ownerUserId, List<PushItemCommand> changes) {
        if (changes == null) {
            throw new DomainException(
                    HttpStatus.BAD_REQUEST,
                    "INVALID_PUSH_BATCH",
                    "changes must not be null.");
        }
        if (changes.size() > properties.maxBatchSize()) {
            throw new DomainException(
                    HttpStatus.BAD_REQUEST,
                    "BATCH_TOO_LARGE",
                    "Push batch exceeds max size of " + properties.maxBatchSize() + ".");
        }

        appUserRepository.lockUserRowForUpdate(ownerUserId);

        List<PushItemResult> results = new ArrayList<>(changes.size());
        int acceptedCount = 0;
        int conflictCount = 0;
        for (PushItemCommand item : changes) {
            PushItemResult result = applyPushItem(ownerUserId, item);
            results.add(result);
            if (result.status() == SyncPushStatus.CONFLICT) {
                conflictCount++;
            } else {
                acceptedCount++;
            }
        }
        log.info("sync_push userId={} total={} accepted={} conflicts={}",
                ownerUserId, changes.size(), acceptedCount, conflictCount);
        return results;
    }

    @Transactional(readOnly = true)
    public PullResult pull(UUID ownerUserId, long cursor, Integer requestedLimit) {
        if (cursor < 0) {
            throw new DomainException(
                    HttpStatus.BAD_REQUEST,
                    "INVALID_CURSOR",
                    "cursor must be zero or positive.");
        }
        int limit = requestedLimit == null ? properties.defaultPullLimit() : requestedLimit;
        if (limit < 1 || limit > properties.maxPullLimit()) {
            throw new DomainException(
                    HttpStatus.BAD_REQUEST,
                    "INVALID_PULL_LIMIT",
                    "limit must be between 1 and " + properties.maxPullLimit() + ".");
        }

        long minValidCursor = retentionRepository.findById(ownerUserId)
                .map(SyncUserRetentionEntity::getMinValidCursor)
                .orElse(0L);
        long highWater = Math.max(minValidCursor, changeLogRepository.findMaxSeqByOwnerUserId(ownerUserId));

        if (cursor > 0 && (cursor < minValidCursor || cursor > highWater)) {
            log.info("sync_pull_resync_required userId={} cursor={} minValidCursor={} highWater={}",
                    ownerUserId, cursor, minValidCursor, highWater);
            return new PullResult(List.of(), 0L, false, true, false);
        }

        if (cursor == 0L) {
            return buildFullSnapshot(ownerUserId, highWater);
        }

        List<ChangeLogEntity> entries = changeLogRepository.findByOwnerUserIdAndSeqGreaterThanOrderBySeqAsc(
                ownerUserId,
                cursor,
                PageRequest.of(0, limit + 1));

        boolean hasMore = entries.size() > limit;
        List<ChangeLogEntity> page = hasMore ? entries.subList(0, limit) : entries;
        if (page.isEmpty()) {
            return new PullResult(List.of(), cursor, false, false, false);
        }

        long nextCursor = page.get(page.size() - 1).getSeq();
        Map<String, ChangeLogEntity> latestByKey = new LinkedHashMap<>();
        for (ChangeLogEntity entry : page) {
            latestByKey.put(entry.getEntityType() + ":" + entry.getEntityId(), entry);
        }

        List<SyncRecordData> changes = new ArrayList<>(latestByKey.size());
        for (ChangeLogEntity entry : latestByKey.values()) {
            SyncEntityType type = SyncEntityType.fromWireName(entry.getEntityType());
            if (type.isAppendOnly()) {
                eventRepository.findById(new SyncEventId(ownerUserId, entry.getEntityType(), entry.getEntityId()))
                        .ifPresent(event -> changes.add(toRecord(event)));
            } else {
                aggregateRepository.findById(
                                new SyncAggregateId(ownerUserId, entry.getEntityType(), entry.getEntityId()))
                        .ifPresent(aggregate -> changes.add(toRecord(aggregate)));
            }
        }
        log.info("sync_pull userId={} cursor={} nextCursor={} count={} hasMore={}",
                ownerUserId, cursor, nextCursor, changes.size(), hasMore);
        return new PullResult(changes, nextCursor, hasMore, false, false);
    }

    private PullResult buildFullSnapshot(UUID ownerUserId, long highWater) {
        List<SyncAggregateEntity> aggregates =
                aggregateRepository.findByOwnerUserIdAndDeletedAtIsNullOrderByUpdatedAtAsc(ownerUserId);
        List<SyncEventEntity> events = eventRepository.findByOwnerUserIdOrderByCreatedAtAsc(ownerUserId);
        List<SyncRecordData> records = new ArrayList<>(aggregates.size() + events.size());
        for (SyncAggregateEntity aggregate : aggregates) {
            records.add(toRecord(aggregate));
        }
        for (SyncEventEntity event : events) {
            records.add(toRecord(event));
        }
        log.info("sync_pull_snapshot userId={} nextCursor={} count={}",
                ownerUserId, highWater, records.size());
        return new PullResult(records, highWater, false, false, true);
    }

    private PushItemResult applyPushItem(UUID ownerUserId, PushItemCommand item) {
        SyncEntityType type = SyncEntityType.fromWireName(item.type());
        String id = item.id().trim();
        if (id.isEmpty() || id.length() > 128) {
            throw new DomainException(
                    HttpStatus.BAD_REQUEST,
                    "INVALID_ENTITY_ID",
                    "entity id must be between 1 and 128 characters.");
        }
        if (item.baseVersion() != null && item.baseVersion() < 1L) {
            throw new DomainException(
                    HttpStatus.BAD_REQUEST,
                    "INVALID_BASE_VERSION",
                    "baseVersion must be >= 1 when present.");
        }
        if (item.payload() == null || !item.payload().isObject()) {
            throw new DomainException(
                    HttpStatus.BAD_REQUEST,
                    "INVALID_SYNC_PAYLOAD",
                    "Sync payload must be a JSON object.");
        }
        if (type == SyncEntityType.WORKOUT_SESSION && !item.deleted()) {
            String sessionStatus = item.payload().path("status").asString("").trim();
            if ("ACTIVE".equalsIgnoreCase(sessionStatus)) {
                throw new DomainException(
                        HttpStatus.BAD_REQUEST,
                        "ACTIVE_SESSION_NOT_SYNCABLE",
                        "Active workout sessions cannot be synced until finished.");
            }
        }

        String payloadJson = objectMapper.writeValueAsString(item.payload());
        if (payloadJson.getBytes(StandardCharsets.UTF_8).length > properties.maxPayloadBytes()) {
            throw new DomainException(
                    HttpStatus.CONTENT_TOO_LARGE,
                    "PAYLOAD_TOO_LARGE",
                    "Sync payload exceeds max size of " + properties.maxPayloadBytes() + " bytes.");
        }
        Instant now = clock.instant();

        if (type.isAppendOnly()) {
            if (item.deleted()) {
                throw new DomainException(
                        HttpStatus.BAD_REQUEST,
                        "APPEND_ONLY_DELETE_NOT_ALLOWED",
                        "Append-only events cannot be deleted.");
            }
            return applyAppendOnlyEvent(
                    ownerUserId, type, id, item.updatedAt(), item.payload(), payloadJson, now);
        }

        SyncAggregateId key = new SyncAggregateId(ownerUserId, type.wireName(), id);
        SyncAggregateEntity existing = aggregateRepository.findById(key).orElse(null);

        if (type == SyncEntityType.USER_SETTING) {
            return applyUserSetting(ownerUserId, type, id, item, payloadJson, existing, now);
        }
        if (type == SyncEntityType.BODY_MEASUREMENT) {
            return applyBodyMeasurement(ownerUserId, type, id, item, payloadJson, existing, now);
        }
        return applyStrictOptimistic(ownerUserId, type, id, item, payloadJson, existing, now);
    }

    private PushItemResult applyAppendOnlyEvent(
            UUID ownerUserId,
            SyncEntityType type,
            String id,
            Instant clientCreatedAt,
            JsonNode incomingPayload,
            String payloadJson,
            Instant now) {
        SyncEventId key = new SyncEventId(ownerUserId, type.wireName(), id);
        SyncEventEntity existing = eventRepository.findById(key).orElse(null);
        if (existing != null) {
            if (jsonEquals(existing.getPayload(), incomingPayload)) {
                return new PushItemResult(
                        type.wireName(),
                        id,
                        SyncPushStatus.ACCEPTED,
                        1L,
                        existing.getCreatedAt(),
                        null,
                        null);
            }
            return new PushItemResult(
                    type.wireName(),
                    id,
                    SyncPushStatus.CONFLICT,
                    1L,
                    existing.getCreatedAt(),
                    1L,
                    toRecord(existing));
        }
        eventRepository.save(new SyncEventEntity(
                ownerUserId,
                type.wireName(),
                id,
                payloadJson,
                clientCreatedAt,
                now));
        changeLogRepository.save(new ChangeLogEntity(
                ownerUserId,
                type.wireName(),
                id,
                1L,
                false,
                now));
        return new PushItemResult(
                type.wireName(),
                id,
                SyncPushStatus.ACCEPTED,
                1L,
                now,
                null,
                null);
    }

    private PushItemResult applyUserSetting(
            UUID ownerUserId,
            SyncEntityType type,
            String id,
            PushItemCommand item,
            String payloadJson,
            SyncAggregateEntity existing,
            Instant now) {
        if (existing == null) {
            SyncAggregateEntity created = new SyncAggregateEntity(
                    ownerUserId,
                    type.wireName(),
                    id,
                    1L,
                    payloadJson,
                    item.updatedAt(),
                    now,
                    item.deleted() ? now : null);
            aggregateRepository.save(created);
            changeLogRepository.save(new ChangeLogEntity(
                    ownerUserId,
                    type.wireName(),
                    id,
                    1L,
                    item.deleted(),
                    now));
            return new PushItemResult(type.wireName(), id, SyncPushStatus.ACCEPTED, 1L, now, null, null);
        }
        if (existing.getClientUpdatedAt().equals(item.updatedAt())
                && existing.isDeleted() == item.deleted()
                && jsonEquals(existing.getPayload(), item.payload())) {
            return new PushItemResult(
                    type.wireName(),
                    id,
                    SyncPushStatus.ACCEPTED,
                    existing.getServerVersion(),
                    existing.getUpdatedAt(),
                    null,
                    null);
        }
        existing.update(payloadJson, item.updatedAt(), now, item.deleted());
        aggregateRepository.save(existing);
        changeLogRepository.save(new ChangeLogEntity(
                ownerUserId,
                type.wireName(),
                id,
                existing.getServerVersion(),
                item.deleted(),
                now));
        return new PushItemResult(
                type.wireName(),
                id,
                SyncPushStatus.ACCEPTED,
                existing.getServerVersion(),
                now,
                null,
                null);
    }

    private PushItemResult applyBodyMeasurement(
            UUID ownerUserId,
            SyncEntityType type,
            String id,
            PushItemCommand item,
            String payloadJson,
            SyncAggregateEntity existing,
            Instant now) {
        if (existing == null) {
            SyncAggregateEntity created = new SyncAggregateEntity(
                    ownerUserId,
                    type.wireName(),
                    id,
                    1L,
                    payloadJson,
                    item.updatedAt(),
                    now,
                    item.deleted() ? now : null);
            aggregateRepository.save(created);
            changeLogRepository.save(new ChangeLogEntity(
                    ownerUserId,
                    type.wireName(),
                    id,
                    1L,
                    item.deleted(),
                    now));
            SyncPushStatus status = item.baseVersion() == null
                    ? SyncPushStatus.ACCEPTED
                    : SyncPushStatus.ACCEPTED_WITH_CONFLICT_WARNING;
            return new PushItemResult(type.wireName(), id, status, 1L, now, null, null);
        }

        if (isIdempotentRetry(existing, item)) {
            return new PushItemResult(
                    type.wireName(),
                    id,
                    SyncPushStatus.ACCEPTED,
                    existing.getServerVersion(),
                    existing.getUpdatedAt(),
                    null,
                    null);
        }

        long previousVersion = existing.getServerVersion();
        boolean versionMatches = item.baseVersion() != null && item.baseVersion().equals(previousVersion);
        existing.update(payloadJson, item.updatedAt(), now, item.deleted());
        aggregateRepository.save(existing);
        changeLogRepository.save(new ChangeLogEntity(
                ownerUserId,
                type.wireName(),
                id,
                existing.getServerVersion(),
                item.deleted(),
                now));
        if (versionMatches) {
            return new PushItemResult(
                    type.wireName(),
                    id,
                    SyncPushStatus.ACCEPTED,
                    existing.getServerVersion(),
                    now,
                    null,
                    null);
        }
        return new PushItemResult(
                type.wireName(),
                id,
                SyncPushStatus.ACCEPTED_WITH_CONFLICT_WARNING,
                existing.getServerVersion(),
                now,
                previousVersion,
                null);
    }

    private PushItemResult applyStrictOptimistic(
            UUID ownerUserId,
            SyncEntityType type,
            String id,
            PushItemCommand item,
            String payloadJson,
            SyncAggregateEntity existing,
            Instant now) {
        if (existing == null) {
            if (item.baseVersion() != null) {
                return new PushItemResult(
                        type.wireName(),
                        id,
                        SyncPushStatus.CONFLICT,
                        0L,
                        null,
                        null,
                        null);
            }
            SyncAggregateEntity created = new SyncAggregateEntity(
                    ownerUserId,
                    type.wireName(),
                    id,
                    1L,
                    payloadJson,
                    item.updatedAt(),
                    now,
                    item.deleted() ? now : null);
            aggregateRepository.save(created);
            changeLogRepository.save(new ChangeLogEntity(
                    ownerUserId,
                    type.wireName(),
                    id,
                    1L,
                    item.deleted(),
                    now));
            return new PushItemResult(type.wireName(), id, SyncPushStatus.ACCEPTED, 1L, now, null, null);
        }

        if (isIdempotentRetry(existing, item)) {
            return new PushItemResult(
                    type.wireName(),
                    id,
                    SyncPushStatus.ACCEPTED,
                    existing.getServerVersion(),
                    existing.getUpdatedAt(),
                    null,
                    null);
        }

        if (item.baseVersion() != null && item.baseVersion().equals(existing.getServerVersion())) {
            existing.update(payloadJson, item.updatedAt(), now, item.deleted());
            aggregateRepository.save(existing);
            changeLogRepository.save(new ChangeLogEntity(
                    ownerUserId,
                    type.wireName(),
                    id,
                    existing.getServerVersion(),
                    item.deleted(),
                    now));
            return new PushItemResult(
                    type.wireName(),
                    id,
                    SyncPushStatus.ACCEPTED,
                    existing.getServerVersion(),
                    now,
                    null,
                    null);
        }

        return new PushItemResult(
                type.wireName(),
                id,
                SyncPushStatus.CONFLICT,
                existing.getServerVersion(),
                existing.getUpdatedAt(),
                existing.getServerVersion(),
                toRecord(existing));
    }

    private boolean isIdempotentRetry(SyncAggregateEntity existing, PushItemCommand item) {
        boolean isCreateRetry = item.baseVersion() == null && existing.getServerVersion() == 1L;
        boolean isUpdateRetry = item.baseVersion() != null
                && existing.getServerVersion() == item.baseVersion() + 1L;
        return (isCreateRetry || isUpdateRetry)
                && existing.getClientUpdatedAt().equals(item.updatedAt())
                && existing.isDeleted() == item.deleted()
                && jsonEquals(existing.getPayload(), item.payload());
    }

    private boolean jsonEquals(String storedJson, JsonNode incomingPayload) {
        JsonNode storedNode = objectMapper.readTree(storedJson);
        return storedNode.equals(incomingPayload);
    }

    private SyncRecordData toRecord(SyncAggregateEntity aggregate) {
        JsonNode payload = aggregate.isDeleted() ? null : objectMapper.readTree(aggregate.getPayload());
        return new SyncRecordData(
                aggregate.getEntityType(),
                aggregate.getEntityId(),
                aggregate.getServerVersion(),
                aggregate.getUpdatedAt(),
                aggregate.isDeleted(),
                payload);
    }

    private SyncRecordData toRecord(SyncEventEntity event) {
        return new SyncRecordData(
                event.getEntityType(),
                event.getEntityId(),
                1L,
                event.getCreatedAt(),
                false,
                objectMapper.readTree(event.getPayload()));
    }

    public record PushItemCommand(
            String type,
            String id,
            Long baseVersion,
            Instant updatedAt,
            boolean deleted,
            JsonNode payload) {
    }

    public record PushItemResult(
            String type,
            String id,
            SyncPushStatus status,
            long serverVersion,
            Instant serverUpdatedAt,
            Long previousServerVersion,
            SyncRecordData serverRecord) {
    }

    public record SyncRecordData(
            String type,
            String id,
            long serverVersion,
            Instant updatedAt,
            boolean deleted,
            JsonNode payload) {
    }

    public record PullResult(
            List<SyncRecordData> changes,
            long nextCursor,
            boolean hasMore,
            boolean resyncRequired,
            boolean fullSnapshot) {
    }
}
