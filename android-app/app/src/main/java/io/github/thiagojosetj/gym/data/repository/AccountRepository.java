package io.github.thiagojosetj.gym.data.repository;

import android.os.Build;

import androidx.annotation.Nullable;
import androidx.annotation.WorkerThread;
import androidx.lifecycle.LiveData;
import androidx.lifecycle.MediatorLiveData;
import androidx.lifecycle.MutableLiveData;
import androidx.lifecycle.Transformations;

import java.time.Clock;
import java.util.List;
import java.util.Objects;
import java.util.function.Consumer;

import io.github.thiagojosetj.gym.core.AppExecutors;
import io.github.thiagojosetj.gym.data.local.AppDatabase;
import io.github.thiagojosetj.gym.data.local.entity.AppMetadataEntity;
import io.github.thiagojosetj.gym.data.local.entity.SyncConflictEntity;
import io.github.thiagojosetj.gym.data.local.entity.SyncStateEntity;
import io.github.thiagojosetj.gym.data.local.entity.UserProfileEntity;
import io.github.thiagojosetj.gym.data.prefs.SecureTokenStore;
import io.github.thiagojosetj.gym.data.prefs.SecureTokenStore.AuthSession;
import io.github.thiagojosetj.gym.data.remote.FlowGymApiClient;
import io.github.thiagojosetj.gym.data.remote.FlowGymApiClient.AuthPayload;
import io.github.thiagojosetj.gym.data.sync.SyncEngine;
import io.github.thiagojosetj.gym.data.sync.SyncEngine.SyncResult;
import io.github.thiagojosetj.gym.domain.util.IdGenerator;
import io.github.thiagojosetj.gym.service.SyncScheduler;

/**
 * Manages local-to-cloud account linking, login merge choice, safe logout, and manual sync
 * triggers (docs/SYNC.md §7). Offline workout logging never depends on this class.
 */
public final class AccountRepository {

    public enum MergeChoice {
        MERGE_LOCAL_DATA,
        KEEP_SEPARATE_PROFILE
    }

    public static final class AccountUiState {
        public final boolean signedIn;
        @Nullable
        public final String email;
        @Nullable
        public final String displayName;
        public final String serverBaseUrl;
        public final int pendingCount;
        public final int unresolvedConflictsCount;
        @Nullable
        public final Long lastSyncAtMs;
        public final boolean syncing;

        public AccountUiState(
                boolean signedIn,
                @Nullable String email,
                @Nullable String displayName,
                String serverBaseUrl,
                int pendingCount,
                int unresolvedConflictsCount,
                @Nullable Long lastSyncAtMs,
                boolean syncing) {
            this.signedIn = signedIn;
            this.email = email;
            this.displayName = displayName;
            this.serverBaseUrl = serverBaseUrl;
            this.pendingCount = pendingCount;
            this.unresolvedConflictsCount = unresolvedConflictsCount;
            this.lastSyncAtMs = lastSyncAtMs;
            this.syncing = syncing;
        }
    }

    private final AppDatabase database;
    private final SecureTokenStore tokenStore;
    private final FlowGymApiClient apiClient;
    private final SyncEngine syncEngine;
    private final SyncScheduler syncScheduler;
    private final AppExecutors executors;
    private final Clock clock;
    private final IdGenerator ids;

    private final MutableLiveData<Boolean> syncing = new MutableLiveData<>(false);
    private final MutableLiveData<Integer> authEpoch = new MutableLiveData<>(0);

    public AccountRepository(
            AppDatabase database,
            SecureTokenStore tokenStore,
            FlowGymApiClient apiClient,
            SyncEngine syncEngine,
            SyncScheduler syncScheduler,
            AppExecutors executors,
            Clock clock,
            IdGenerator ids) {
        this.database = database;
        this.tokenStore = tokenStore;
        this.apiClient = apiClient;
        this.syncEngine = syncEngine;
        this.syncScheduler = syncScheduler;
        this.executors = executors;
        this.clock = clock;
        this.ids = ids;
    }

    public LiveData<AccountUiState> observeState() {
        LiveData<String> currentUserLive = database.metadataDao().observe(AppMetadataEntity.KEY_CURRENT_USER_ID);
        return Transformations.switchMap(currentUserLive, userId -> {
            MediatorLiveData<AccountUiState> out = new MediatorLiveData<>();
            if (userId == null) {
                out.setValue(buildState(null, 0, 0, null, Boolean.TRUE.equals(syncing.getValue())));
                return out;
            }
            LiveData<Integer> pendingLive = database.syncDao().observePendingCountForUser(userId);
            LiveData<Integer> conflictLive = database.syncDao().observeUnresolvedConflictCount(userId);
            LiveData<SyncStateEntity> syncStateLive = database.syncDao().observeState(SyncEngine.scopeFor(userId));

            Runnable recompute = () -> {
                int pending = pendingLive.getValue() == null ? 0 : pendingLive.getValue();
                int conflicts = conflictLive.getValue() == null ? 0 : conflictLive.getValue();
                SyncStateEntity state = syncStateLive.getValue();
                Long lastSync = state == null ? null : state.lastSuccessAt;
                boolean isSyncing = Boolean.TRUE.equals(syncing.getValue());
                out.setValue(buildState(userId, pending, conflicts, lastSync, isSyncing));
            };

            out.addSource(pendingLive, v -> recompute.run());
            out.addSource(conflictLive, v -> recompute.run());
            out.addSource(syncStateLive, v -> recompute.run());
            out.addSource(syncing, v -> recompute.run());
            out.addSource(authEpoch, v -> recompute.run());
            recompute.run();
            return out;
        });
    }

    public void hasLocalData(Consumer<Boolean> onResult, Consumer<Throwable> onError) {
        executors.runOnDisk(() -> {
            String currentId = database.metadataDao().get(AppMetadataEntity.KEY_CURRENT_USER_ID);
            if (currentId == null) {
                return false;
            }
            return database.syncDao().countOwnedRecordsForUser(currentId) > 0;
        }, onResult, onError);
    }

    public void register(
            @Nullable String serverBaseUrl,
            String email,
            String password,
            @Nullable String displayName,
            Consumer<SyncResult> onDone,
            Consumer<Throwable> onError) {
        executors.runOnDisk(() -> {
            String baseUrl = FlowGymApiClient.normalizeBaseUrl(serverBaseUrl);
            String label = deviceLabel();
            AuthPayload auth = apiClient.register(baseUrl, email, password, displayName, label);
            AuthSession session = toSession(auth, label, baseUrl);
            database.runInTransaction(() -> activateAccountInDb(session, MergeChoice.MERGE_LOCAL_DATA));
            tokenStore.save(session);
            syncScheduler.enqueueIfSignedIn();
            syncing.postValue(true);
            try {
                return syncEngine.syncNow();
            } finally {
                syncing.postValue(false);
                bumpAuthEpoch();
            }
        }, onDone, onError);
    }

    public void login(
            @Nullable String serverBaseUrl,
            String email,
            String password,
            MergeChoice mergeChoice,
            Consumer<SyncResult> onDone,
            Consumer<Throwable> onError) {
        executors.runOnDisk(() -> {
            String baseUrl = FlowGymApiClient.normalizeBaseUrl(serverBaseUrl);
            String label = deviceLabel();
            AuthPayload auth = apiClient.login(baseUrl, email, password, label);
            AuthSession session = toSession(auth, label, baseUrl);
            database.runInTransaction(() -> activateAccountInDb(session, mergeChoice));
            tokenStore.save(session);
            syncScheduler.enqueueIfSignedIn();
            syncing.postValue(true);
            try {
                return syncEngine.syncNow();
            } finally {
                syncing.postValue(false);
                bumpAuthEpoch();
            }
        }, onDone, onError);
    }

    public void loginWithGoogle(
            @Nullable String serverBaseUrl,
            String idToken,
            MergeChoice mergeChoice,
            Consumer<SyncResult> onDone,
            Consumer<Throwable> onError) {
        executors.runOnDisk(() -> {
            String baseUrl = FlowGymApiClient.normalizeBaseUrl(serverBaseUrl);
            String label = deviceLabel();
            AuthPayload auth = apiClient.loginWithGoogle(baseUrl, idToken, label);
            AuthSession session = toSession(auth, label, baseUrl);
            database.runInTransaction(() -> activateAccountInDb(session, mergeChoice));
            tokenStore.save(session);
            syncScheduler.enqueueIfSignedIn();
            syncing.postValue(true);
            try {
                return syncEngine.syncNow();
            } finally {
                syncing.postValue(false);
                bumpAuthEpoch();
            }
        }, onDone, onError);
    }

    public void logout(boolean keepLocalCopy, Runnable onDone, Consumer<Throwable> onError) {
        executors.runOnDisk(() -> {
            AuthSession session = tokenStore.load();
            if (session != null) {
                try {
                    apiClient.logout(session.serverBaseUrl, session.refreshToken);
                } catch (Exception ignored) {
                    // Logout must still succeed locally when offline (docs/SYNC.md §7).
                }
            }
            tokenStore.clear();
            syncScheduler.cancelAll();
            database.runInTransaction(() -> applyLocalLogout(session, keepLocalCopy));
            bumpAuthEpoch();
            return null;
        }, ignored -> onDone.run(), onError);
    }

    public void syncNow(Consumer<SyncResult> onDone, Consumer<Throwable> onError) {
        executors.runOnDisk(() -> {
            syncing.postValue(true);
            try {
                return syncEngine.syncNow();
            } finally {
                syncing.postValue(false);
                bumpAuthEpoch();
            }
        }, onDone, onError);
    }

    public void loadUnresolvedConflicts(
            Consumer<List<SyncConflictEntity>> onResult,
            Consumer<Throwable> onError) {
        executors.runOnDisk(() -> {
            String currentId = database.metadataDao().get(AppMetadataEntity.KEY_CURRENT_USER_ID);
            if (currentId == null) {
                return java.util.Collections.emptyList();
            }
            return database.syncDao().findUnresolvedConflicts(currentId);
        }, onResult, onError);
    }

    public void resolveConflict(String conflictId, Runnable onDone, Consumer<Throwable> onError) {
        executors.runOnDisk(() -> {
            String currentId = database.metadataDao().get(AppMetadataEntity.KEY_CURRENT_USER_ID);
            if (currentId != null) {
                database.syncDao().markConflictResolved(conflictId, currentId, clock.millis());
            }
            return null;
        }, ignored -> onDone.run(), onError);
    }

    @WorkerThread
    private void activateAccountInDb(AuthSession session, MergeChoice mergeChoice) {
        long now = clock.millis();
        String previousUserId = database.metadataDao().get(AppMetadataEntity.KEY_CURRENT_USER_ID);

        UserProfileEntity remoteProfile = database.userProfileDao().findById(session.userId);
        if (remoteProfile == null) {
            remoteProfile = new UserProfileEntity();
            remoteProfile.id = session.userId;
            remoteProfile.createdAt = now;
        }
        remoteProfile.displayName = session.displayName;
        remoteProfile.isLocal = false;
        remoteProfile.remoteUserId = session.userId;
        remoteProfile.updatedAt = now;
        database.userProfileDao().insert(remoteProfile);

        if (previousUserId != null && !previousUserId.equals(session.userId)) {
            if (mergeChoice == MergeChoice.MERGE_LOCAL_DATA) {
                database.syncDao().reassignAllData(previousUserId, session.userId);
                UserProfileEntity prev = database.userProfileDao().findById(previousUserId);
                if (prev != null && prev.isLocal) {
                    database.syncDao().deleteUserProfile(previousUserId);
                }
                database.metadataDao().delete(AppMetadataEntity.KEY_LOCAL_USER_ID);
            } else {
                UserProfileEntity prev = database.userProfileDao().findById(previousUserId);
                if (prev != null && prev.isLocal) {
                    database.metadataDao().put(
                            new AppMetadataEntity(AppMetadataEntity.KEY_LOCAL_USER_ID, previousUserId));
                }
            }
        }

        database.metadataDao().put(
                new AppMetadataEntity(AppMetadataEntity.KEY_CURRENT_USER_ID, session.userId));
    }

    @WorkerThread
    private void applyLocalLogout(@Nullable AuthSession session, boolean keepLocalCopy) {
        long now = clock.millis();
        String currentId = database.metadataDao().get(AppMetadataEntity.KEY_CURRENT_USER_ID);
        String savedSeparateLocalId = database.metadataDao().get(AppMetadataEntity.KEY_LOCAL_USER_ID);

        if (keepLocalCopy && currentId != null) {
            String newLocalId = ids.newId();
            UserProfileEntity local = new UserProfileEntity();
            local.id = newLocalId;
            local.displayName = session != null ? session.displayName : null;
            local.isLocal = true;
            local.remoteUserId = null;
            local.createdAt = now;
            local.updatedAt = now;
            database.userProfileDao().insert(local);

            database.syncDao().reassignAllData(currentId, newLocalId);
            database.syncDao().deleteUserProfile(currentId);
            database.metadataDao().put(
                    new AppMetadataEntity(AppMetadataEntity.KEY_CURRENT_USER_ID, newLocalId));
            return;
        }

        if (currentId != null) {
            database.syncDao().wipeUserData(currentId);
        }

        if (savedSeparateLocalId != null
                && database.userProfileDao().findById(savedSeparateLocalId) != null) {
            database.metadataDao().put(
                    new AppMetadataEntity(AppMetadataEntity.KEY_CURRENT_USER_ID, savedSeparateLocalId));
            database.metadataDao().delete(AppMetadataEntity.KEY_LOCAL_USER_ID);
            return;
        }

        String fallbackLocalId = ids.newId();
        UserProfileEntity local = new UserProfileEntity();
        local.id = fallbackLocalId;
        local.isLocal = true;
        local.remoteUserId = null;
        local.createdAt = now;
        local.updatedAt = now;
        database.userProfileDao().insert(local);
        database.metadataDao().put(
                new AppMetadataEntity(AppMetadataEntity.KEY_CURRENT_USER_ID, fallbackLocalId));
        database.metadataDao().delete(AppMetadataEntity.KEY_LOCAL_USER_ID);
    }

    private AccountUiState buildState(
            @Nullable String currentUserId,
            int pendingCount,
            int unresolvedConflictsCount,
            @Nullable Long lastSyncAtMs,
            boolean isSyncing) {
        AuthSession session = tokenStore.load();
        boolean signedIn = session != null && Objects.equals(currentUserId, session.userId);
        return new AccountUiState(
                signedIn,
                signedIn ? session.email : null,
                signedIn ? session.displayName : null,
                signedIn ? session.serverBaseUrl : FlowGymApiClient.DEFAULT_BASE_URL,
                pendingCount,
                unresolvedConflictsCount,
                lastSyncAtMs,
                isSyncing);
    }

    private void bumpAuthEpoch() {
        Integer current = authEpoch.getValue();
        authEpoch.postValue((current == null ? 0 : current) + 1);
    }

    private static AuthSession toSession(AuthPayload auth, String deviceLabel, String baseUrl) {
        return new AuthSession(
                auth.userId,
                auth.email,
                auth.displayName,
                auth.accessToken,
                auth.refreshToken,
                auth.expiresAtMs,
                deviceLabel,
                baseUrl);
    }

    private static String deviceLabel() {
        String model = Build.MODEL == null ? "" : Build.MODEL.trim();
        return model.isEmpty() ? "Android" : model;
    }
}
