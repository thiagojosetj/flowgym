package io.github.thiagojosetj.gym.update;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import java.io.File;
import java.io.IOException;

public class UpdateWorkTest {
    @Rule public TemporaryFolder files = new TemporaryFolder();
    private final UpdateRelease release = new UpdateRelease("2", 2, 1,
            "aaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaa", "https://example.invalid/update.apk");

    private static final class State implements UpdateWork.State {
        boolean permitted = true;
        boolean workout;
        boolean installing;
        boolean attempted;
        boolean workoutAfterDownload;
        @Override public boolean permitted() { return permitted; }
        @Override public boolean workoutActive() { return workout; }
        @Override public boolean installing() { return installing; }
        @Override public boolean alreadyAttempted(int code) { return attempted; }
    }

    private final class Operations implements UpdateWork.Operations {
        final State state;
        File file;
        int fetches;
        int installs;
        boolean revokeOnDownload;
        boolean failInstall;
        Runnable duringCopy = () -> {};
        Operations(State state) { this.state = state; }
        @Override public UpdateRelease latest() { fetches++; return release; }
        @Override public File download(UpdateRelease ignored) throws IOException {
            file = files.newFile();
            if (revokeOnDownload) state.permitted = false;
            if (state.workoutAfterDownload) state.workout = true;
            return file;
        }
        @Override public void install(File apk, UpdateRelease ignored, UpdateWork.CommitGuard guard)
                throws IOException {
            assertTrue(apk.exists());
            state.installing = true;
            try {
                duringCopy.run();
                guard.check();
            } finally {
                state.installing = false;
            }
            installs++;
            if (failInstall) throw new IOException("test");
            state.attempted = true;
        }
    }

    @Test public void noNetworkDuringWorkoutOrWithoutConsent() throws Exception {
        State state = new State();
        Operations operations = new Operations(state);
        state.workout = true;
        UpdateWork.run(1, state, operations);
        state.workout = false;
        state.permitted = false;
        UpdateWork.run(1, state, operations);
        state.permitted = true;
        state.installing = true;
        UpdateWork.run(1, state, operations);
        assertEquals(0, operations.fetches);
    }

    @Test public void revocationDuringDownloadDeletesFileWithoutInstalling() throws Exception {
        State state = new State();
        Operations operations = new Operations(state);
        operations.revokeOnDownload = true;
        UpdateWork.run(1, state, operations);
        assertEquals(0, operations.installs);
        assertFalse(operations.file.exists());
        assertFalse(state.attempted);
    }

    @Test public void workoutStartingImmediatelyBeforeInstallDefersAndCleansUp() throws Exception {
        State state = new State();
        state.workoutAfterDownload = true;
        Operations operations = new Operations(state);
        UpdateWork.run(1, state, operations);
        assertEquals(0, operations.installs);
        assertFalse(operations.file.exists());
        assertFalse(state.attempted);
    }

    @Test public void workoutStartingDuringTheSessionCopyPreventsCommit() throws Exception {
        State state = new State();
        assertDeferredDuringCopy(state, () -> state.workout = true);
    }

    @Test public void permissionLostDuringTheSessionCopyPreventsCommit() throws Exception {
        State state = new State();
        // The job evaluates network, cancellation and the original consent token in permitted().
        assertDeferredDuringCopy(state, () -> state.permitted = false);
    }

    @Test public void interruptionDuringTheSessionCopyPreventsCommit() throws Exception {
        try {
            assertDeferredDuringCopy(new State(), () -> Thread.currentThread().interrupt());
        } finally {
            Thread.interrupted();
        }
    }

    private void assertDeferredDuringCopy(State state, Runnable change) throws Exception {
        Operations operations = new Operations(state);
        operations.duringCopy = change;
        try {
            UpdateWork.run(1, state, operations);
            fail("Submitted an update despite revoked permission or active workout");
        } catch (IOException expected) {
            assertEquals(0, operations.installs);
            assertFalse(state.attempted);
            assertFalse(operations.file.exists());
        }
    }

    @Test public void installsOnlyNewVersionsAndRemovesTheFileEvenOnFailure() throws Exception {
        State state = new State();
        Operations operations = new Operations(state);
        UpdateWork.run(2, state, operations);
        assertEquals(0, operations.installs);
        operations.failInstall = true;
        try {
            UpdateWork.run(1, state, operations);
            fail("Expected installation failure");
        } catch (IOException expected) {
            assertFalse(state.attempted);
            assertFalse(operations.file.exists());
        }
        operations.failInstall = false;
        UpdateWork.run(1, state, operations);
        assertTrue(state.attempted);
        assertFalse(operations.file.exists());
        UpdateWork.run(1, state, operations);
        assertEquals(2, operations.installs);
    }
}
