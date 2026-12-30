package io.github.thiagojosetj.gym.sharing.application;

import io.github.thiagojosetj.gym.identity.persistence.AppUserRepository;
import io.github.thiagojosetj.gym.shared.domain.DomainException;
import io.github.thiagojosetj.gym.shared.domain.Ids;
import io.github.thiagojosetj.gym.sharing.domain.ShareCodeGenerator;
import io.github.thiagojosetj.gym.sharing.domain.ShareKind;
import io.github.thiagojosetj.gym.sharing.domain.SharingErrorCode;
import io.github.thiagojosetj.gym.sharing.persistence.ShareLinkEntity;
import io.github.thiagojosetj.gym.sharing.persistence.ShareLinkRepository;
import io.github.thiagojosetj.gym.sharing.web.CreateShareRequest;
import io.github.thiagojosetj.gym.sharing.web.ResolvedShareResponse;
import io.github.thiagojosetj.gym.sharing.web.ShareSnapshotPayload;
import io.github.thiagojosetj.gym.sharing.web.ShareSummaryResponse;
import io.github.thiagojosetj.gym.sharing.web.SharedExerciseDto;
import io.github.thiagojosetj.gym.sharing.web.SharedGroupDto;
import io.github.thiagojosetj.gym.sharing.web.SharedRoutineDto;
import io.github.thiagojosetj.gym.sharing.web.SharedRoutineSlotDto;
import io.github.thiagojosetj.gym.sharing.web.SharedSetDto;
import io.github.thiagojosetj.gym.sharing.web.SharedTemplateDto;
import io.github.thiagojosetj.gym.sharing.web.SharedTemplateExerciseDto;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.ObjectMapper;

import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.function.Supplier;

/**
 * Application service for publishing, resolving, listing, and revoking immutable shared workout
 * and routine snapshots (PRODUCT_SPEC §14, ADR-0047).
 */
@Service
public class SharingService {

    private static final Logger log = LoggerFactory.getLogger(SharingService.class);
    private static final int MAX_CODE_GENERATION_ATTEMPTS = 5;
    private static final long MAX_SHARE_WEIGHT_GRAMS = 1_000_000L;
    private static final Set<String> VALID_TRACKING_TYPES = Set.of(
            "WEIGHT_REPS", "BODYWEIGHT_REPS", "REPS_ONLY", "DURATION", "WEIGHT_DURATION");
    private static final Set<String> VALID_LOAD_BASES = Set.of("TOTAL", "PER_IMPLEMENT");
    private static final Set<String> VALID_LATERALITIES = Set.of("BILATERAL", "UNILATERAL");
    private static final Set<String> VALID_SIDE_MODES = Set.of("COMBINED", "PER_SIDE");
    private static final Set<String> VALID_ROUTINE_KINDS = Set.of("WEEKLY", "CYCLE");

    private final AppUserRepository appUserRepository;
    private final ShareLinkRepository repository;
    private final ShareLinkWriter shareLinkWriter;
    private final SharingProperties properties;
    private final ObjectMapper objectMapper;
    private final Clock clock;
    private final ShareCodeGenerator codeGenerator = new ShareCodeGenerator();
    private final Supplier<String> shortCodeSupplier;

    @Autowired
    public SharingService(
            AppUserRepository appUserRepository,
            ShareLinkRepository repository,
            ShareLinkWriter shareLinkWriter,
            SharingProperties properties,
            ObjectMapper objectMapper,
            Clock clock) {
        this.appUserRepository = appUserRepository;
        this.repository = repository;
        this.shareLinkWriter = shareLinkWriter;
        this.properties = properties;
        this.objectMapper = objectMapper;
        this.clock = clock;
        this.shortCodeSupplier = codeGenerator::nextShortCode;
    }

    public SharingService(
            AppUserRepository appUserRepository,
            ShareLinkRepository repository,
            ShareLinkWriter shareLinkWriter,
            SharingProperties properties,
            ObjectMapper objectMapper,
            Clock clock,
            Supplier<String> shortCodeSupplier) {
        this.appUserRepository = appUserRepository;
        this.repository = repository;
        this.shareLinkWriter = shareLinkWriter;
        this.properties = properties;
        this.objectMapper = objectMapper;
        this.clock = clock;
        this.shortCodeSupplier = shortCodeSupplier;
    }

    @Transactional
    public ShareSummaryResponse createShare(UUID ownerUserId, CreateShareRequest request) {
        boolean includeWeights = Boolean.TRUE.equals(request.includePlannedWeights());
        boolean includeNotes = Boolean.TRUE.equals(request.includeNotes());
        Instant now = clock.instant();
        Instant expiresAt = computeExpiration(now, request.expiresInDays());

        String sourceId;
        String title;
        ShareSnapshotPayload sanitizedPayload;

        if (request.kind() == ShareKind.WORKOUT_TEMPLATE) {
            if (request.template() == null || request.routine() != null) {
                throw invalidPayload("WORKOUT_TEMPLATE share requires template and must not include routine.");
            }
            SharedTemplateDto cleanTemplate = sanitizeTemplate(request.template(), includeWeights, includeNotes);
            sourceId = fallbackId(cleanTemplate.sourceTemplateId());
            title = cleanTemplate.name();
            sanitizedPayload = new ShareSnapshotPayload(cleanTemplate, null);
        } else if (request.kind() == ShareKind.ROUTINE) {
            if (request.routine() == null || request.template() != null) {
                throw invalidPayload("ROUTINE share requires routine and must not include template.");
            }
            SharedRoutineDto cleanRoutine = sanitizeRoutine(request.routine(), includeWeights, includeNotes);
            sourceId = fallbackId(cleanRoutine.sourceRoutineId());
            title = cleanRoutine.name();
            sanitizedPayload = new ShareSnapshotPayload(null, cleanRoutine);
        } else {
            throw invalidPayload("Unsupported share kind.");
        }

        String snapshotJson = objectMapper.writeValueAsString(sanitizedPayload);
        if (snapshotJson.getBytes(StandardCharsets.UTF_8).length > properties.maxSnapshotBytes()) {
            throw new DomainException(
                    HttpStatus.CONTENT_TOO_LARGE,
                    SharingErrorCode.SHARE_PAYLOAD_TOO_LARGE,
                    "Shared snapshot exceeds max size of " + properties.maxSnapshotBytes() + " bytes.");
        }
        appUserRepository.lockUserRowForUpdate(ownerUserId);
        long activeShares = repository.countActiveByOwnerUserId(ownerUserId, now);
        if (activeShares >= properties.maxActiveSharesPerUser()) {
            throw new DomainException(
                    HttpStatus.TOO_MANY_REQUESTS,
                    SharingErrorCode.ACTIVE_SHARE_LIMIT_REACHED,
                    "Active share limit of " + properties.maxActiveSharesPerUser() + " reached.");
        }
        ShareLinkEntity saved = persistWithUniqueCode(
                ownerUserId,
                request.kind(),
                sourceId,
                title,
                includeWeights,
                includeNotes,
                snapshotJson,
                now,
                expiresAt);

        log.info("share_created shareId={} ownerUserId={} kind={}",
                saved.getId(), ownerUserId, saved.getKind());
        return toSummary(saved);
    }

    @Transactional(readOnly = true)
    public List<ShareSummaryResponse> listMyShares(UUID ownerUserId, ShareKind kind, String sourceId) {
        List<ShareLinkEntity> entities;
        String trimmedSourceId = normalizeOptional(sourceId);
        if (kind != null && trimmedSourceId != null) {
            entities = repository.findByOwnerUserIdAndKindAndSourceIdOrderByCreatedAtDesc(
                    ownerUserId, kind, trimmedSourceId);
        } else {
            entities = repository.findByOwnerUserIdOrderByCreatedAtDesc(ownerUserId);
            if (kind != null) {
                entities = entities.stream().filter(e -> e.getKind() == kind).toList();
            }
            if (trimmedSourceId != null) {
                entities = entities.stream().filter(e -> trimmedSourceId.equals(e.getSourceId())).toList();
            }
        }
        return entities.stream().map(this::toSummary).toList();
    }

    @Transactional(readOnly = true)
    public ResolvedShareResponse resolveShare(String codeOrToken) {
        if (codeOrToken == null || codeOrToken.trim().isEmpty()) {
            throw new DomainException(
                    HttpStatus.NOT_FOUND,
                    SharingErrorCode.SHARE_NOT_FOUND,
                    "Shared link or code not found.");
        }
        String trimmed = codeOrToken.trim();
        Optional<ShareLinkEntity> found = Optional.empty();
        String normalizedCode = ShareCodeGenerator.normalizeShortCodeIfValid(trimmed);
        if (normalizedCode != null) {
            found = repository.findByShareCode(normalizedCode);
        }
        if (found.isEmpty()) {
            found = repository.findByShareToken(trimmed);
        }
        ShareLinkEntity entity = found.orElseThrow(() -> new DomainException(
                HttpStatus.NOT_FOUND,
                SharingErrorCode.SHARE_NOT_FOUND,
                "Shared link or code not found."));

        if (entity.getRevokedAt() != null) {
            throw new DomainException(
                    HttpStatus.GONE,
                    SharingErrorCode.SHARE_REVOKED,
                    "This shared link was revoked by its author.");
        }
        Instant now = clock.instant();
        if (entity.getExpiresAt() != null && !entity.getExpiresAt().isAfter(now)) {
            throw new DomainException(
                    HttpStatus.GONE,
                    SharingErrorCode.SHARE_EXPIRED,
                    "This shared link has expired.");
        }

        ShareSnapshotPayload payload = objectMapper.readValue(entity.getSnapshot(), ShareSnapshotPayload.class);
        log.info("share_resolved shareId={} kind={}", entity.getId(), entity.getKind());
        return new ResolvedShareResponse(
                entity.getKind(),
                entity.getShareCode(),
                entity.getTitle(),
                entity.isIncludePlannedWeights(),
                entity.isIncludeNotes(),
                entity.getCreatedAt(),
                entity.getExpiresAt(),
                payload.template(),
                payload.routine());
    }

    @Transactional
    public void revokeShare(UUID ownerUserId, UUID shareId) {
        ShareLinkEntity entity = repository.findByIdAndOwnerUserId(shareId, ownerUserId)
                .orElseThrow(() -> new DomainException(
                        HttpStatus.NOT_FOUND,
                        SharingErrorCode.SHARE_NOT_FOUND,
                        "Shared link not found."));
        if (entity.getRevokedAt() == null) {
            entity.revoke(clock.instant());
            repository.save(entity);
            log.info("share_revoked shareId={} ownerUserId={}", shareId, ownerUserId);
        }
    }

    private ShareLinkEntity persistWithUniqueCode(
            UUID ownerUserId,
            ShareKind kind,
            String sourceId,
            String title,
            boolean includeWeights,
            boolean includeNotes,
            String snapshotJson,
            Instant now,
            Instant expiresAt) {
        for (int attempt = 0; attempt < MAX_CODE_GENERATION_ATTEMPTS; attempt++) {
            String code = shortCodeSupplier.get();
            if (repository.existsByShareCode(code)) {
                continue;
            }
            UUID id = Ids.newUuid(clock);
            String token = codeGenerator.nextOpaqueToken();
            ShareLinkEntity entity = new ShareLinkEntity(
                    id,
                    ownerUserId,
                    kind,
                    sourceId,
                    title,
                    code,
                    token,
                    includeWeights,
                    includeNotes,
                    snapshotJson,
                    now,
                    expiresAt);
            try {
                return shareLinkWriter.saveAndFlushInNewTransaction(entity);
            } catch (DataIntegrityViolationException ex) {
                if (attempt == MAX_CODE_GENERATION_ATTEMPTS - 1) {
                    throw ex;
                }
            }
        }
        throw new IllegalStateException("Failed to allocate unique share code.");
    }

    private Instant computeExpiration(Instant now, Integer expiresInDays) {
        if (expiresInDays == null) {
            return null;
        }
        if (expiresInDays < 1 || expiresInDays > properties.maxExpirationDays()) {
            throw new DomainException(
                    HttpStatus.BAD_REQUEST,
                    SharingErrorCode.INVALID_EXPIRATION,
                    "expiresInDays must be between 1 and " + properties.maxExpirationDays() + ".");
        }
        return now.plus(expiresInDays, ChronoUnit.DAYS);
    }

    private SharedTemplateDto sanitizeTemplate(
            SharedTemplateDto raw,
            boolean includeWeights,
            boolean includeNotes) {
        List<SharedGroupDto> groups = new ArrayList<>();
        if (raw.groups() != null) {
            for (int i = 0; i < raw.groups().size(); i++) {
                SharedGroupDto g = raw.groups().get(i);
                if (g.position() != i) {
                    throw invalidPayload("Template group position must be contiguous 0..N-1.");
                }
                groups.add(new SharedGroupDto(
                        g.label().trim(),
                        normalizeOptional(g.techniqueCode()),
                        g.restAfterRoundSeconds(),
                        g.position()));
            }
        }

        List<SharedTemplateExerciseDto> exercises = new ArrayList<>(raw.exercises().size());
        for (SharedTemplateExerciseDto ex : raw.exercises()) {
            if (!VALID_SIDE_MODES.contains(ex.sideMode())) {
                throw invalidPayload("Invalid sideMode: " + ex.sideMode());
            }
            if (ex.groupPosition() != null && (ex.groupPosition() < 0 || ex.groupPosition() >= groups.size())) {
                throw invalidPayload("Exercise groupPosition out of bounds.");
            }
            SharedExerciseDto cleanExercise = sanitizeExercise(ex.exercise());
            List<SharedSetDto> sets = new ArrayList<>(ex.sets().size());
            for (SharedSetDto s : ex.sets()) {
                if (s.targetRepsMin() != null && s.targetRepsMax() != null && s.targetRepsMin() > s.targetRepsMax()) {
                    throw invalidPayload("Set targetRepsMin must be <= targetRepsMax.");
                }
                if (s.targetWeightGrams() != null
                        && (s.targetWeightGrams() < -MAX_SHARE_WEIGHT_GRAMS
                                || s.targetWeightGrams() > MAX_SHARE_WEIGHT_GRAMS)) {
                    throw invalidPayload("Set targetWeightGrams must be within ±1,000,000 g.");
                }
                sets.add(new SharedSetDto(
                        s.position(),
                        s.targetRepsMin(),
                        s.targetRepsMax(),
                        includeWeights ? s.targetWeightGrams() : null,
                        s.targetDurationSeconds(),
                        s.restSeconds(),
                        normalizeOptional(s.techniqueCode())));
            }
            exercises.add(new SharedTemplateExerciseDto(
                    ex.position(),
                    ex.groupPosition(),
                    ex.restSeconds(),
                    includeNotes ? normalizeOptional(ex.notes()) : null,
                    ex.sideMode(),
                    normalizeOptional(ex.techniqueCode()),
                    cleanExercise,
                    sets));
        }

        return new SharedTemplateDto(
                normalizeOptional(raw.sourceTemplateId()),
                raw.name().trim(),
                normalizeOptional(raw.description()),
                includeNotes ? normalizeOptional(raw.notes()) : null,
                groups,
                exercises);
    }

    private SharedExerciseDto sanitizeExercise(SharedExerciseDto raw) {
        if (!VALID_TRACKING_TYPES.contains(raw.trackingType())) {
            throw invalidPayload("Invalid trackingType: " + raw.trackingType());
        }
        if (!VALID_LOAD_BASES.contains(raw.loadBasis())) {
            throw invalidPayload("Invalid loadBasis: " + raw.loadBasis());
        }
        if (!VALID_LATERALITIES.contains(raw.laterality())) {
            throw invalidPayload("Invalid laterality: " + raw.laterality());
        }
        boolean supportsLoad = "WEIGHT_REPS".equals(raw.trackingType())
                || "WEIGHT_DURATION".equals(raw.trackingType());
        String loadBasis = supportsLoad ? raw.loadBasis() : "TOTAL";
        int implementCount = !supportsLoad || "TOTAL".equals(loadBasis) ? 1 : raw.implementCount();
        return new SharedExerciseDto(
                normalizeOptional(raw.catalogCode()),
                raw.name().trim(),
                raw.trackingType(),
                loadBasis,
                implementCount,
                raw.laterality(),
                cleanCodes(raw.primaryMuscleCodes()),
                cleanCodes(raw.secondaryMuscleCodes()),
                cleanCodes(raw.equipmentCodes()),
                normalizeOptional(raw.description()),
                normalizeOptional(raw.instructions()),
                normalizeOptional(raw.tips()),
                normalizeOptional(raw.commonMistakes()));
    }

    private SharedRoutineDto sanitizeRoutine(
            SharedRoutineDto raw,
            boolean includeWeights,
            boolean includeNotes) {
        if (!VALID_ROUTINE_KINDS.contains(raw.kind())) {
            throw invalidPayload("Invalid routine kind: " + raw.kind());
        }
        if ("WEEKLY".equals(raw.kind()) && raw.slots().size() != 7) {
            throw invalidPayload("WEEKLY routine must contain exactly 7 slots.");
        }
        List<SharedTemplateDto> templates = new ArrayList<>(raw.templates().size());
        for (SharedTemplateDto tpl : raw.templates()) {
            templates.add(sanitizeTemplate(tpl, includeWeights, includeNotes));
        }
        List<SharedRoutineSlotDto> slots = new ArrayList<>(raw.slots().size());
        boolean hasWorkout = false;
        for (int i = 0; i < raw.slots().size(); i++) {
            SharedRoutineSlotDto slot = raw.slots().get(i);
            if (slot.dayIndex() != i) {
                throw invalidPayload("Routine slot dayIndex must be contiguous 0..N-1.");
            }
            if (slot.templateIndex() != null) {
                if (slot.templateIndex() < 0 || slot.templateIndex() >= templates.size()) {
                    throw invalidPayload("Routine slot templateIndex out of bounds.");
                }
                hasWorkout = true;
            }
            slots.add(new SharedRoutineSlotDto(
                    slot.dayIndex(),
                    slot.templateIndex(),
                    normalizeOptional(slot.label())));
        }
        if (!hasWorkout) {
            throw invalidPayload("Routine must include at least one workout slot.");
        }
        return new SharedRoutineDto(
                normalizeOptional(raw.sourceRoutineId()),
                raw.name().trim(),
                raw.kind(),
                slots,
                templates);
    }

    private ShareSummaryResponse toSummary(ShareLinkEntity entity) {
        String shareUrl = properties.publicBaseUrl() + "/s/" + entity.getShareCode();
        String deepLinkUrl = "flowgym://share/" + entity.getShareCode();
        return new ShareSummaryResponse(
                entity.getId(),
                entity.getKind(),
                entity.getSourceId(),
                entity.getTitle(),
                entity.getShareCode(),
                entity.getShareToken(),
                shareUrl,
                deepLinkUrl,
                entity.isIncludePlannedWeights(),
                entity.isIncludeNotes(),
                entity.getCreatedAt(),
                entity.getExpiresAt(),
                entity.getRevokedAt());
    }

    private static List<String> cleanCodes(List<String> input) {
        if (input == null || input.isEmpty()) {
            return List.of();
        }
        return input.stream()
                .map(SharingService::normalizeOptional)
                .filter(s -> s != null)
                .distinct()
                .toList();
    }

    private static String normalizeOptional(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }

    private String fallbackId(String sourceId) {
        return sourceId != null ? sourceId : Ids.newUuid(clock).toString();
    }

    private static DomainException invalidPayload(String message) {
        return new DomainException(HttpStatus.BAD_REQUEST, SharingErrorCode.INVALID_SHARE_PAYLOAD, message);
    }
}
