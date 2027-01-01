package io.github.thiagojosetj.gym.update;

import java.io.File;
import java.io.IOException;

/** One bounded attempt. The checks are repeated because consent and workouts can change during download. */
final class UpdateWork {
    interface State {
        boolean permitted();
        boolean workoutActive();
        boolean installing();
        boolean alreadyAttempted(int code);
    }

    interface CommitGuard {
        void check() throws IOException;
    }

    interface Operations {
        UpdateRelease latest() throws IOException;
        File download(UpdateRelease release) throws IOException;
        void install(File file, UpdateRelease release, CommitGuard guard) throws IOException;
    }

    private UpdateWork() {}

    private static boolean ready(State state) {
        return !Thread.currentThread().isInterrupted() && state.permitted()
                && !state.installing() && !state.workoutActive();
    }

    static void run(int installedCode, State state, Operations operations) throws IOException {
        if (!ready(state)) return;
        UpdateRelease release = operations.latest();
        if (release == null || release.code() <= installedCode || !ready(state)
                || state.alreadyAttempted(release.code())) return;
        File file = operations.download(release);
        if (file == null) throw new IOException("Download unavailable");
        try {
            if (!ready(state)) return;
            // The installer persists the attempt and session id together before handing it to Android.
            // During copy we own the installer lock, so checking installing() again would reject us.
            operations.install(file, release, () -> {
                if (state.workoutActive() || !state.permitted() || Thread.currentThread().isInterrupted()) {
                    throw new IOException("Automatic update deferred");
                }
            });
        } finally {
            // The installer must have copied the APK before returning.
            file.delete();
        }
    }
}
