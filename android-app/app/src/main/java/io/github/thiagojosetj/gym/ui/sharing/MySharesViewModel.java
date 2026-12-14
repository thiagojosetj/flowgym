package io.github.thiagojosetj.gym.ui.sharing;

import androidx.annotation.Nullable;
import androidx.lifecycle.LiveData;
import androidx.lifecycle.MutableLiveData;
import androidx.lifecycle.ViewModel;

import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Objects;

import io.github.thiagojosetj.gym.core.Event;
import io.github.thiagojosetj.gym.data.remote.FlowGymApiClient.ShareLinkRecord;
import io.github.thiagojosetj.gym.data.repository.ShareRepository;
import io.github.thiagojosetj.gym.data.repository.ShareRepository.ShareException;
import io.github.thiagojosetj.gym.data.repository.ShareRepository.ShareFailure;
import io.github.thiagojosetj.gym.domain.sharing.ShareLinkStatus;

/**
 * Loads and manages all share links published by the signed-in user (active, expired, and revoked).
 */
public class MySharesViewModel extends ViewModel {

    public static final class ShareRow {
        public final ShareLinkRecord record;
        public final ShareLinkStatus status;
        public final boolean revoking;

        public ShareRow(ShareLinkRecord record, ShareLinkStatus status, boolean revoking) {
            this.record = record;
            this.status = status;
            this.revoking = revoking;
        }
    }

    public static final class UiState {
        public final boolean loading;
        public final List<ShareRow> items;
        @Nullable
        public final ShareFailure error;
        @Nullable
        public final String revokingId;
        public final int activeCount;
        public final int inactiveCount;

        public UiState(boolean loading, List<ShareRow> items, @Nullable ShareFailure error,
                       @Nullable String revokingId, int activeCount, int inactiveCount) {
            this.loading = loading;
            this.items = Collections.unmodifiableList(new ArrayList<>(items));
            this.error = error;
            this.revokingId = revokingId;
            this.activeCount = activeCount;
            this.inactiveCount = inactiveCount;
        }
    }

    private final ShareRepository sharing;
    private final Clock clock;
    private final MutableLiveData<UiState> state = new MutableLiveData<>(
            new UiState(true, Collections.emptyList(), null, null, 0, 0));
    private final MutableLiveData<Event<String>> feedback = new MutableLiveData<>();
    private boolean initialized;
    private long loadGeneration;
    @Nullable
    private String activeRevokingId;

    public MySharesViewModel(ShareRepository sharing, Clock clock) {
        this.sharing = sharing;
        this.clock = clock;
    }

    public LiveData<UiState> state() {
        return state;
    }

    public LiveData<Event<String>> feedback() {
        return feedback;
    }

    public void ensureLoaded() {
        if (!initialized) {
            initialized = true;
            load();
        }
    }

    public void load() {
        initialized = true;
        long token = ++loadGeneration;
        UiState current = currentState();
        state.setValue(new UiState(
                true, current.items, null, activeRevokingId, current.activeCount, current.inactiveCount));

        sharing.listAllMyShares(records -> {
            if (token != loadGeneration) {
                return;
            }
            Instant now = clock.instant();
            List<ShareRow> rows = new ArrayList<>(records.size());
            int active = 0;
            int inactive = 0;
            for (ShareLinkRecord record : records) {
                ShareLinkStatus status = ShareLinkStatus.of(now, record.expiresAt, record.revokedAt);
                if (status == ShareLinkStatus.ACTIVE) {
                    active++;
                } else {
                    inactive++;
                }
                boolean revoking = activeRevokingId != null && Objects.equals(record.id, activeRevokingId);
                rows.add(new ShareRow(record, status, revoking));
            }
            state.setValue(new UiState(false, rows, null, activeRevokingId, active, inactive));
        }, throwable -> {
            if (token != loadGeneration) {
                return;
            }
            ShareFailure failure = (throwable instanceof ShareException se)
                    ? se.failure : ShareFailure.SERVER_ERROR;
            state.setValue(new UiState(false, Collections.emptyList(), failure, activeRevokingId, 0, 0));
        });
    }

    public void revoke(String shareId, String successMessage, String errorMessage) {
        if (activeRevokingId != null) {
            return;
        }
        activeRevokingId = shareId;
        UiState current = currentState();
        state.setValue(withRevoking(current, shareId));
        sharing.revokeShare(shareId, () -> {
            activeRevokingId = null;
            feedback.setValue(new Event<>(successMessage));
            load();
        }, throwable -> {
            activeRevokingId = null;
            state.setValue(withRevoking(currentState(), null));
            feedback.setValue(new Event<>(errorMessage));
        });
    }

    private UiState currentState() {
        UiState current = state.getValue();
        return current != null
                ? current
                : new UiState(false, Collections.emptyList(), null, null, 0, 0);
    }

    private static UiState withRevoking(UiState base, @Nullable String revokingId) {
        List<ShareRow> updated = new ArrayList<>(base.items.size());
        for (ShareRow row : base.items) {
            boolean revoking = revokingId != null && Objects.equals(row.record.id, revokingId);
            updated.add(new ShareRow(row.record, row.status, revoking));
        }
        return new UiState(
                base.loading, updated, base.error, revokingId, base.activeCount, base.inactiveCount);
    }
}
