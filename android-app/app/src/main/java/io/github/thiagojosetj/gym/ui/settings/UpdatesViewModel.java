package io.github.thiagojosetj.gym.ui.settings;

import android.app.Activity;

import androidx.annotation.Nullable;
import androidx.lifecycle.LiveData;
import androidx.lifecycle.MutableLiveData;
import androidx.lifecycle.ViewModel;

import java.io.IOException;
import java.lang.ref.WeakReference;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

import io.github.thiagojosetj.gym.update.UpdateRelease;

/** A manual action lives across rotation, but leaving this screen cancels unfinished transfers. */
public final class UpdatesViewModel extends ViewModel {
    enum Phase { IDLE, CHECKING, CURRENT, AVAILABLE, CHECK_FAILED, DOWNLOADING, ACTIVE_WORKOUT,
        INSTALL_FAILED, SUBMITTED }

    record State(Phase phase, @Nullable UpdateRelease release) {
        boolean busy() {
            return phase == Phase.CHECKING || phase == Phase.DOWNLOADING;
        }
    }

    interface Source {
        UpdateRelease latest() throws IOException;
        boolean submit(WeakReference<Activity> caller, UpdateRelease release) throws IOException;
    }

    private final MutableLiveData<State> state = new MutableLiveData<>(new State(Phase.IDLE, null));
    private final int installedCode;
    private final Source source;
    private final ExecutorService worker;

    UpdatesViewModel(int installedCode, Source source) {
        this(installedCode, source, Executors.newSingleThreadExecutor(
                runnable -> new Thread(runnable, "manual-update")));
    }

    UpdatesViewModel(int installedCode, Source source, ExecutorService worker) {
        this.installedCode = installedCode;
        this.source = source;
        this.worker = worker;
    }

    LiveData<State> state() {
        return state;
    }

    void check() {
        State current = state.getValue();
        if (current == null || current.busy() || worker.isShutdown()) return;
        state.setValue(new State(Phase.CHECKING, null));
        worker.execute(() -> {
            try {
                UpdateRelease release = source.latest();
                if (release == null) throw new IOException();
                state.postValue(release.code() > installedCode ? new State(Phase.AVAILABLE, release)
                        : new State(Phase.CURRENT, null));
            } catch (IOException | RuntimeException unavailable) {
                state.postValue(new State(Phase.CHECK_FAILED, null));
            }
        });
    }

    void install(Activity caller) {
        State current = state.getValue();
        if (current == null || current.busy() || current.release() == null || worker.isShutdown()) return;
        UpdateRelease release = current.release();
        WeakReference<Activity> target = new WeakReference<>(caller);
        state.setValue(new State(Phase.DOWNLOADING, release));
        worker.execute(() -> {
            try {
                if (source.submit(target, release)) {
                    state.postValue(new State(Phase.SUBMITTED, null));
                } else {
                    state.postValue(new State(Phase.ACTIVE_WORKOUT, release));
                }
            } catch (IOException | RuntimeException unavailable) {
                state.postValue(new State(Phase.INSTALL_FAILED, release));
            }
        });
    }

    @Override protected void onCleared() {
        worker.shutdownNow();
    }
}
