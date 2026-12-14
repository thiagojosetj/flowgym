package io.github.thiagojosetj.gym.ui.sharing;

import androidx.annotation.Nullable;
import androidx.lifecycle.LiveData;
import androidx.lifecycle.MutableLiveData;
import androidx.lifecycle.ViewModel;

import io.github.thiagojosetj.gym.core.Event;
import io.github.thiagojosetj.gym.data.repository.ShareRepository;
import io.github.thiagojosetj.gym.data.repository.ShareRepository.ImportResult;
import io.github.thiagojosetj.gym.data.repository.ShareRepository.ResolvedShare;
import io.github.thiagojosetj.gym.data.repository.ShareRepository.ShareException;
import io.github.thiagojosetj.gym.data.repository.ShareRepository.ShareFailure;

/** ViewModel for resolving a shared link/code, previewing it honestly, and importing a copy. */
public final class ShareImportViewModel extends ViewModel {

    public static final class UiState {
        public final boolean loading;
        public final boolean importing;
        @Nullable
        public final ResolvedShare resolved;
        @Nullable
        public final ShareFailure error;

        public UiState(boolean loading, boolean importing,
                       @Nullable ResolvedShare resolved, @Nullable ShareFailure error) {
            this.loading = loading;
            this.importing = importing;
            this.resolved = resolved;
            this.error = error;
        }
    }

    private final ShareRepository repository;
    private final MutableLiveData<UiState> state = new MutableLiveData<>(
            new UiState(false, false, null, null));
    private final MutableLiveData<Event<ImportResult>> imported = new MutableLiveData<>();
    private boolean initialLookupTriggered;
    private long lookupGeneration;
    private boolean importCompleted;

    public ShareImportViewModel(ShareRepository repository) {
        this.repository = repository;
    }

    public LiveData<UiState> state() {
        return state;
    }

    public LiveData<Event<ImportResult>> imported() {
        return imported;
    }

    public void maybeAutoLookup(@Nullable String initialCodeOrLink) {
        if (initialLookupTriggered || initialCodeOrLink == null || initialCodeOrLink.trim().isEmpty()) {
            return;
        }
        initialLookupTriggered = true;
        lookup(initialCodeOrLink);
    }

    public void lookup(String rawInput) {
        UiState current = state.getValue();
        if (current != null && current.importing) {
            return;
        }
        importCompleted = false;
        long token = ++lookupGeneration;
        state.setValue(new UiState(true, false, null, null));
        repository.resolveShare(
                rawInput,
                resolved -> {
                    if (token != lookupGeneration) {
                        return;
                    }
                    state.setValue(new UiState(false, false, resolved, null));
                },
                error -> {
                    if (token != lookupGeneration) {
                        return;
                    }
                    state.setValue(new UiState(false, false, null, mapFailure(error)));
                });
    }

    public void confirmImport() {
        UiState current = state.getValue();
        if (current == null || current.resolved == null
                || current.loading || current.importing || importCompleted) {
            return;
        }
        lookupGeneration++;
        ResolvedShare target = current.resolved;
        state.setValue(new UiState(false, true, target, null));
        repository.importResolved(
                target,
                result -> {
                    importCompleted = true;
                    state.setValue(new UiState(false, false, target, null));
                    imported.setValue(new Event<>(result));
                },
                error -> state.setValue(new UiState(false, false, target, mapFailure(error))));
    }

    private static ShareFailure mapFailure(Throwable error) {
        if (error instanceof ShareException se) {
            return se.failure;
        }
        return ShareFailure.SERVER_ERROR;
    }
}
