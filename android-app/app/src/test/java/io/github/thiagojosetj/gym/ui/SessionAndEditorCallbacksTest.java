package io.github.thiagojosetj.gym.ui;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import androidx.arch.core.executor.testing.InstantTaskExecutorRule;
import androidx.test.core.app.ApplicationProvider;
import androidx.test.ext.junit.runners.AndroidJUnit4;

import org.junit.After;
import org.junit.Before;
import org.junit.Rule;
import org.junit.Test;
import org.junit.runner.RunWith;

import java.time.ZoneOffset;
import java.util.ArrayDeque;
import java.util.Collections;
import java.util.Queue;
import java.util.concurrent.atomic.AtomicReference;

import io.github.thiagojosetj.gym.AppContainer;
import io.github.thiagojosetj.gym.core.AppExecutors;
import io.github.thiagojosetj.gym.data.local.AppDatabase;
import io.github.thiagojosetj.gym.data.repository.ActiveSessionRepository;
import io.github.thiagojosetj.gym.data.repository.ExerciseRepository;
import io.github.thiagojosetj.gym.data.repository.HistoryRepository;
import io.github.thiagojosetj.gym.data.repository.TemplateRepository;
import io.github.thiagojosetj.gym.domain.library.ExerciseFilter;
import io.github.thiagojosetj.gym.domain.library.ExerciseSummary;
import io.github.thiagojosetj.gym.domain.session.FinishReview;
import io.github.thiagojosetj.gym.domain.session.SessionExercise;
import io.github.thiagojosetj.gym.domain.session.SetValues;
import io.github.thiagojosetj.gym.ui.history.SessionDetailViewModel;
import io.github.thiagojosetj.gym.ui.session.ActiveSessionViewModel;
import io.github.thiagojosetj.gym.ui.templates.editor.TemplateEditorState;
import io.github.thiagojosetj.gym.ui.templates.editor.TemplateEditorViewModel;
import io.github.thiagojosetj.gym.testutil.LiveDataTestUtil;
import io.github.thiagojosetj.gym.testutil.TestContainers;

@RunWith(AndroidJUnit4.class)
public class SessionAndEditorCallbacksTest {
    @Rule public InstantTaskExecutorRule instant = new InstantTaskExecutorRule();
    private final Queue<Runnable> callbacks = new ArrayDeque<>();
    private AppDatabase db;
    private AppContainer app;
    private AppExecutors delayed;

    @Before public void setUp() {
        db = TestContainers.inMemoryDatabase();
        app = TestContainers.create(db);
        app.start();
        // Run real repository writes immediately and hold their main-thread callbacks.
        delayed = new AppExecutors(Runnable::run, callbacks::add);
    }

    @After public void tearDown() { db.close(); }

    private void drain() {
        while (!callbacks.isEmpty()) callbacks.remove().run();
    }

    private String template() throws Exception {
        String exercise = null;
        for (ExerciseSummary item : LiveDataTestUtil.getOrAwaitValue(
                app.exercises.observeLibrary(ExerciseFilter.none()))) {
            if (item.name().equals("Supino reto com barra")) exercise = item.id();
        }
        assertNotNull(exercise);
        TemplateEditorViewModel vm = new TemplateEditorViewModel(app.templates, app.exercises,
                app.techniques, app.settings, app.ids, null);
        vm.rename("Push");
        vm.addExercises(Collections.singletonList(exercise));
        vm.save();
        return LiveDataTestUtil.getOrAwaitValue(app.templates.observeTemplates()).get(0).id();
    }

    private String start(String template) {
        AtomicReference<String> id = new AtomicReference<>();
        app.activeSessions.startFromTemplate(template, id::set, e -> { throw new AssertionError(e); });
        assertNotNull(id.get());
        return id.get();
    }

    private ActiveSessionViewModel active(String id) {
        ActiveSessionRepository repo = new ActiveSessionRepository(db, app.users, delayed,
                app.clock, () -> ZoneOffset.UTC, app.ids, app.achievements, () -> false);
        ActiveSessionViewModel vm = new ActiveSessionViewModel(repo, app.techniques, app.history,
                app.settings, app.clock, ApplicationProvider.getApplicationContext().getResources(), id);
        vm.session().observeForever(ignored -> { });
        assertNotNull(vm.session().getValue());
        return vm;
    }

    @Test public void aHeaderAloneMustNeverOfferToFinishWithoutConfirmation() throws Exception {
        String id = start(template());
        ActiveSessionViewModel vm = new ActiveSessionViewModel(app.activeSessions, app.techniques,
                app.history, app.settings, app.clock, ApplicationProvider.getApplicationContext()
                .getResources(), id);
        // Room can deliver the header before its sets. Checking only the last emission hides the
        // instant when the fragment could have taken the shortcut for an all-confirmed session.
        AtomicReference<FinishReview> firstAvailable = new AtomicReference<>();
        vm.session().observeForever(session -> {
            if (session != null) firstAvailable.compareAndSet(null, vm.finishReview());
        });
        assertNotNull(firstAvailable.get());
        assertTrue(firstAvailable.get().needsConfirmation());
        assertEquals(vm.session().getValue().totalSets(), firstAvailable.get().pendingCount());
    }

    @Test public void finishingFromTheRepsFieldPreviewsTheSameSetThatTheSummaryCounts() throws Exception {
        ActiveSessionViewModel vm = active(start(template()));
        String set = vm.session().getValue().exercises().get(0).sets().get(0).id();
        vm.onRepsTyped(set, "7");
        // A touch on Finish can leave the field focused. Reps alone suffice even without a load.
        FinishReview review = vm.finishReview();
        assertNotNull(review);
        vm.finish(review);
        drain();
        assertEquals(1, vm.summary().performedSets());
        assertEquals(7, vm.summary().totalReps());
        assertFalse(review.wouldRecordNothing());
        assertEquals(Collections.singletonList(set), review.setIdsToComplete());
    }

    @Test public void clearingTheLastRepsBeforeLeavingTheFieldRemovesTheSetFromThePreview() throws Exception {
        ActiveSessionViewModel vm = active(start(template()));
        String set = vm.session().getValue().exercises().get(0).sets().get(0).id();
        vm.onWeightTyped(set, "40");
        vm.onRepsTyped(set, "8");
        vm.flushDraft(set);
        assertEquals(Integer.valueOf(8), vm.session().getValue().setById(set).values().reps());
        vm.onRepsTyped(set, "");
        FinishReview review = vm.finishReview();
        assertNotNull(review);
        vm.finish(review);
        drain();
        assertEquals(0, vm.summary().performedSets());
        assertTrue(review.wouldRecordNothing());
        assertEquals(1, review.partiallyFilled().size());
        assertEquals(set, review.partiallyFilled().get(0).setId());
    }

    @Test public void focusedDropCountsItsRepsWithoutBecomingAnotherSetInThePreview() throws Exception {
        ActiveSessionViewModel vm = active(start(template()));
        String parent = vm.session().getValue().exercises().get(0).sets().get(0).id();
        vm.addSegment(parent);
        drain();
        vm.onRepsTyped(parent, "8");
        vm.confirmSet(parent);
        drain();
        String drop = vm.session().getValue().setById(parent).segments().get(0).id();
        vm.onRepsTyped(drop, "5");
        FinishReview review = vm.finishReview();
        assertNotNull(review);
        vm.finish(review);
        drain();
        assertEquals(1, vm.summary().performedSets());
        assertEquals(13, vm.summary().totalReps());
        assertEquals(1, review.alreadyCompleted());
        assertTrue(review.readyToComplete().isEmpty());
        assertEquals(Collections.singletonList(drop), review.segmentIdsToComplete());
    }

    @Test public void aLoneDecimalSeparatorCannotEraseAStoredWeightOrFinishTheSet() throws Exception {
        ActiveSessionViewModel vm = active(start(template()));
        String set = vm.session().getValue().exercises().get(0).sets().get(0).id();
        vm.onWeightTyped(set, "20");
        vm.onRepsTyped(set, "8");
        vm.flushDraft(set);
        for (String invalid : new String[]{",", ".", "20,5."}) {
            vm.onWeightTyped(set, invalid);
            vm.flushDraft(set);
            assertNull(vm.finishReview());
            assertEquals(ActiveSessionViewModel.SessionEvent.INVALID_DRAFT, vm.events().getValue().peek());
            assertEquals(20_000, vm.session().getValue().setById(set).values().weight().grams());
        }
        vm.onWeightTyped(set, "42,");
        vm.finish(vm.finishReview());
        drain();
        assertEquals(336_000, vm.summary().volumeGrams());
    }

    @Test public void invalidTextCannotQuietlyFinishWithTheOlderSavedNumber() throws Exception {
        ActiveSessionViewModel vm = active(start(template()));
        String id = vm.session().getValue().exercises().get(0).sets().get(0).id();
        vm.onRepsTyped(id, "6");
        vm.flushDraft(id);
        vm.onRepsTyped(id, "1234567");
        assertNull(vm.finishReview());
        assertEquals(ActiveSessionViewModel.SessionEvent.INVALID_DRAFT, vm.events().getValue().peek());
        assertNull(vm.summary());
        assertEquals(Integer.valueOf(6), vm.session().getValue().setById(id).values().reps());
        vm.onRepsTyped(id, "8");
        vm.finish(vm.finishReview());
        drain();
        assertEquals(8, vm.summary().totalReps());
    }

    @Test public void previewDoesNotWriteAndAnAddedSetRequiresAnotherReview() throws Exception {
        ActiveSessionViewModel vm = active(start(template()));
        SessionExercise exercise = vm.session().getValue().exercises().get(0);
        String id = exercise.sets().get(0).id();
        vm.onRepsTyped(id, "9");
        FinishReview prior = vm.finishReview();
        assertNotNull(prior);
        assertNull(vm.session().getValue().setById(id).values().reps());
        vm.addSet(exercise.id());
        drain();
        vm.finish(prior);
        drain();
        assertEquals(ActiveSessionViewModel.SessionEvent.REVIEW_CHANGED, vm.events().getValue().peek());
        assertNull(vm.summary());
        assertNull(vm.session().getValue().setById(id).values().reps());
        assertEquals(prior.pendingCount() + 1, vm.finishReview().pendingCount());
        vm.finish(vm.finishReview());
        drain();
        assertEquals(9, vm.summary().totalReps());
    }

    @Test public void changingRepsAfterThePromptRequiresReviewEvenWhenTheCountsMatch() throws Exception {
        ActiveSessionViewModel vm = active(start(template()));
        String set = vm.session().getValue().exercises().get(0).sets().get(0).id();
        vm.onRepsTyped(set, "7");
        FinishReview prior = vm.finishReview();
        vm.onRepsTyped(set, "9");
        vm.finish(prior);
        drain();
        assertEquals(ActiveSessionViewModel.SessionEvent.REVIEW_CHANGED, vm.events().getValue().peek());
        assertNull(vm.summary());
        assertNull(vm.session().getValue().setById(set).values().reps());
        vm.finish(vm.finishReview());
        drain();
        assertEquals(9, vm.summary().totalReps());
    }

    @Test public void aNewStoredValueCannotBeOverwrittenByTheOldPrompt() throws Exception {
        String id = start(template());
        ActiveSessionViewModel vm = active(id);
        String set = vm.session().getValue().exercises().get(0).sets().get(0).id();
        vm.onRepsTyped(set, "7");
        FinishReview prior = vm.finishReview();
        // The still-focused field keeps showing 7 over a different value committed to Room.
        app.activeSessions.saveTypedValues(id, set, new SetValues(null, 9, null, null, null));
        vm.finish(prior);
        drain();
        assertEquals(ActiveSessionViewModel.SessionEvent.REVIEW_CHANGED, vm.events().getValue().peek());
        assertNull(vm.summary());
        assertEquals(Integer.valueOf(9), vm.session().getValue().setById(set).values().reps());
    }

    @Test public void losingFocusWhileThePromptIsVisibleKeepsTheSameReviewValid() throws Exception {
        ActiveSessionViewModel vm = active(start(template()));
        String set = vm.session().getValue().exercises().get(0).sets().get(0).id();
        vm.onRepsTyped(set, "7");
        FinishReview prior = vm.finishReview();
        vm.flushDraft(set);
        vm.finish(prior);
        drain();
        assertEquals(7, vm.summary().totalReps());
    }

    @Test public void staleDiscardPromptCannotRemoveASetConfirmedSinceItWasOpened() throws Exception {
        ActiveSessionViewModel vm = active(start(template()));
        String set = vm.session().getValue().exercises().get(0).sets().get(0).id();
        FinishReview empty = vm.finishReview();
        assertTrue(empty.wouldRecordNothing());
        vm.onRepsTyped(set, "9");
        vm.confirmSet(set);
        drain();
        vm.discard(empty);
        drain();
        assertEquals(ActiveSessionViewModel.SessionEvent.REVIEW_CHANGED, vm.events().getValue().peek());
        assertNull(vm.summary());
        vm.finish(vm.finishReview());
        drain();
        assertEquals(9, vm.summary().totalReps());
    }

    @Test public void discardRechecksTheDatabaseEvenIfTheScreenHasNotRefreshed() throws Exception {
        String id = start(template());
        ActiveSessionViewModel vm = active(id);
        String set = vm.session().getValue().exercises().get(0).sets().get(0).id();
        FinishReview empty = vm.finishReview();
        app.activeSessions.saveTypedValues(id, set, new SetValues(null, 9, null, null, null));
        AtomicReference<Throwable> failure = new AtomicReference<>();
        app.activeSessions.discard(id, empty, () -> { throw new AssertionError("stale discard"); },
                failure::set);
        assertTrue(failure.get() instanceof ActiveSessionRepository.ReviewChangedException);
        vm.finish(vm.finishReview());
        drain();
        assertEquals(9, vm.summary().totalReps());
    }

    @Test public void failedEndRollsBackFocusedInputAndAllowsRetryWithoutRetyping() throws Exception {
        ActiveSessionViewModel vm = active(start(template()));
        String id = vm.session().getValue().exercises().get(0).sets().get(0).id();
        vm.onRepsTyped(id, "11");
        db.getOpenHelper().getWritableDatabase().execSQL(
                "CREATE TRIGGER reject_end BEFORE UPDATE ON workout_session "
                + "BEGIN SELECT RAISE(FAIL, 'test'); END");
        vm.finish(vm.finishReview());
        drain();
        assertEquals(ActiveSessionViewModel.SessionEvent.FINISH_FAILED, vm.events().getValue().peek());
        assertNull(vm.summary());
        assertNull(vm.session().getValue().setById(id).values().reps());
        db.getOpenHelper().getWritableDatabase().execSQL("DROP TRIGGER reject_end");
        vm.finish(vm.finishReview());
        drain();
        assertEquals(11, vm.summary().totalReps());
    }

    @Test public void endingIsExclusiveUntilFailureOrNavigation() throws Exception {
        String id = start(template());
        ActiveSessionViewModel vm = active(id);
        FinishReview review = vm.finishReview();
        vm.finish(review);
        vm.discard(review);
        vm.finish(review);
        assertEquals(1, callbacks.size());
        drain();
        assertEquals(ActiveSessionViewModel.SessionEvent.FINISHED, vm.events().getValue().peek());
        vm.discard(review);
        assertTrue(callbacks.isEmpty());
    }

    @Test public void removingBothRowsKeepsTheLastRowsDraftAndAllowsConfirmation() throws Exception {
        String id = start(template());
        ActiveSessionViewModel vm = active(id);
        vm.rows().observeForever(ignored -> { });
        SessionExercise exercise = vm.session().getValue().exercises().get(0);
        for (int index = exercise.sets().size() - 1; index >= 2; index--) {
            vm.removeSet(exercise.id(), exercise.sets().get(index).id());
        }
        drain();
        assertEquals(2, vm.session().getValue().exercises().get(0).sets().size());
        String survivor = exercise.sets().get(1).id();
        vm.onRepsTyped(survivor, "7");
        vm.removeSet(exercise.id(), exercise.sets().get(0).id());
        vm.removeSet(exercise.id(), survivor);
        assertEquals(2, callbacks.size());
        drain();
        assertEquals(1, vm.session().getValue().exercises().get(0).sets().size());
        vm.confirmSet(survivor);
        assertEquals(1, callbacks.size());
        drain();
        assertEquals(Integer.valueOf(7), vm.session().getValue().exercises().get(0)
                .sets().get(0).values().reps());
    }

    @Test public void failedRemovalKeepsTypedDraftAndAllowsRetry() throws Exception {
        String id = start(template());
        ActiveSessionViewModel vm = active(id);
        String set = vm.session().getValue().exercises().get(0).sets().get(0).id();
        vm.onRepsTyped(set, "7");
        vm.removeSet("wrong-exercise", set);
        vm.removeSet("wrong-exercise", set);
        assertEquals(1, callbacks.size());
        drain();
        assertEquals(ActiveSessionViewModel.SessionEvent.ACTION_FAILED, vm.events().getValue().peek());
        vm.confirmSet(set);
        vm.confirmSet(set);
        assertEquals(1, callbacks.size());
        drain();
        vm.confirmSet(set);
        assertTrue(callbacks.isEmpty());
        AtomicReference<io.github.thiagojosetj.gym.domain.session.ActiveSession> saved = new AtomicReference<>();
        app.activeSessions.loadSession(id, saved::set, e -> { throw new AssertionError(e); });
        assertEquals(Integer.valueOf(7), saved.get().exercises().get(0).sets().get(0).values().reps());
    }

    @Test public void undoingTheParentAllowsConfirmingItsDropAgain() throws Exception {
        String id = start(template());
        ActiveSessionViewModel vm = active(id);
        vm.rows().observeForever(ignored -> { });
        String parent = vm.session().getValue().exercises().get(0).sets().get(0).id();
        vm.addSegment(parent);
        drain();
        String drop = vm.session().getValue().exercises().get(0).sets().get(0).segments().get(0).id();
        vm.confirmSet(parent);
        drain();
        vm.onRepsTyped(drop, "6");
        vm.confirmSet(drop);
        drain();
        vm.undoSet(parent);
        drain();
        vm.confirmSet(parent);
        drain();
        vm.confirmSet(drop);
        drain();
        assertTrue(vm.session().getValue().exercises().get(0).sets().get(0)
                .segments().get(0).isCompleted());
    }

    @Test public void failedConfirmationKeepsDraftAndFailedEndingCanBeRetried() throws Exception {
        String id = start(template());
        ActiveSessionViewModel vm = active(id);
        String set = vm.session().getValue().exercises().get(0).sets().get(0).id();
        vm.onRepsTyped(set, "9");
        db.getOpenHelper().getWritableDatabase().execSQL(
                "CREATE TRIGGER reject_session BEFORE UPDATE ON workout_session "
                + "BEGIN SELECT RAISE(FAIL, 'test'); END");
        vm.confirmSet(set);
        drain();
        assertEquals(ActiveSessionViewModel.SessionEvent.ACTION_FAILED, vm.events().getValue().peek());
        vm.finish(vm.finishReview());
        drain();
        assertEquals(ActiveSessionViewModel.SessionEvent.FINISH_FAILED, vm.events().getValue().peek());
        db.getOpenHelper().getWritableDatabase().execSQL("DROP TRIGGER reject_session");
        vm.confirmSet(set);
        drain();
        AtomicReference<io.github.thiagojosetj.gym.domain.session.ActiveSession> saved = new AtomicReference<>();
        app.activeSessions.loadSession(id, saved::set, e -> { throw new AssertionError(e); });
        assertEquals(Integer.valueOf(9), saved.get().exercises().get(0).sets().get(0).values().reps());
        vm.finish(vm.finishReview());
        drain();
        assertEquals(ActiveSessionViewModel.SessionEvent.FINISHED, vm.events().getValue().peek());
    }

    @Test public void oldRatingAndNoteFailuresCannotUndoNewerValues() throws Exception {
        String id = start(template());
        app.activeSessions.finish(id, ignored -> { }, e -> { throw new AssertionError(e); });
        HistoryRepository history = new HistoryRepository(db, delayed, app.clock);
        SessionDetailViewModel vm = new SessionDetailViewModel(history, app.settings, id);
        vm.state().observeForever(ignored -> { });
        drain();
        db.getOpenHelper().getWritableDatabase().execSQL(
                "CREATE TRIGGER reject_old BEFORE UPDATE ON workout_session "
                + "WHEN NEW.rating = 2 OR NEW.notes = 'bad' BEGIN SELECT RAISE(FAIL, 'test'); END");
        vm.rate(2);
        vm.rate(5);
        vm.rate(5); // A repeated tap while the latest write is pending must not enqueue a duplicate.
        vm.note("bad");
        vm.note("good");
        assertEquals(4, callbacks.size());
        callbacks.remove().run();
        assertEquals(Integer.valueOf(5), vm.state().getValue().detail().rating());
        callbacks.remove().run();
        callbacks.remove().run();
        assertEquals("good", vm.state().getValue().detail().notes());
        drain();
        assertEquals(Integer.valueOf(5), vm.state().getValue().detail().rating());
        assertEquals("good", vm.state().getValue().detail().notes());
        vm.rate(6);
        assertTrue(callbacks.isEmpty());
        assertEquals(Integer.valueOf(5), vm.state().getValue().detail().rating());
        assertNotNull(vm.ratingFailures().getValue());
    }

    @Test public void failedLatestWriteRestoresLastPersistedValue() throws Exception {
        String id = start(template());
        app.activeSessions.finish(id, ignored -> { }, e -> { throw new AssertionError(e); });
        SessionDetailViewModel vm = new SessionDetailViewModel(new HistoryRepository(db, delayed, app.clock),
                app.settings, id);
        vm.state().observeForever(ignored -> { });
        drain();
        db.getOpenHelper().getWritableDatabase().execSQL(
                "CREATE TRIGGER reject_rating BEFORE UPDATE OF rating ON workout_session "
                + "WHEN NEW.rating = 4 BEGIN SELECT RAISE(FAIL, 'test'); END");
        vm.rate(3);
        vm.rate(4);
        drain();
        assertEquals(Integer.valueOf(3), vm.state().getValue().detail().rating());
    }

    @Test public void editorWaitsForLoadAndSaveAndPreservesDraftOnFailure() throws Exception {
        String id = template();
        TemplateRepository templates = new TemplateRepository(db, app.users, delayed, app.clock, app.ids);
        TemplateEditorViewModel vm = new TemplateEditorViewModel(templates, app.exercises,
                app.techniques, app.settings, app.ids, id);
        assertEquals(TemplateEditorState.Status.LOADING, vm.state().getValue().status());
        vm.save();
        assertEquals(1, callbacks.size());
        drain();
        assertEquals(TemplateEditorState.Status.READY, vm.state().getValue().status());
        vm.rename("Changed");
        db.getOpenHelper().getWritableDatabase().execSQL(
                "CREATE TRIGGER reject_template BEFORE UPDATE ON workout_template "
                + "BEGIN SELECT RAISE(FAIL, 'test'); END");
        vm.save();
        vm.save();
        assertEquals(1, callbacks.size());
        assertEquals(TemplateEditorState.Status.SAVING, vm.state().getValue().status());
        drain();
        assertEquals(TemplateEditorState.Status.READY, vm.state().getValue().status());
        assertEquals("Changed", vm.state().getValue().name());
        assertTrue(vm.hasUnsavedChanges());
        assertFalse(vm.state().getValue().isNew());
    }

    @Test public void failedLoadNeverBecomesAnEditableEmptyTemplate() {
        TemplateRepository templates = new TemplateRepository(db, app.users, delayed, app.clock, app.ids);
        TemplateEditorViewModel vm = new TemplateEditorViewModel(templates, app.exercises,
                app.techniques, app.settings, app.ids, "missing");
        drain();
        assertEquals(TemplateEditorState.Status.LOAD_FAILED, vm.state().getValue().status());
        vm.rename("replacement");
        vm.save();
        assertTrue(callbacks.isEmpty());
        assertNull(vm.state().getValue().notes());
    }

    private String benchId() throws Exception {
        String exercise = null;
        for (ExerciseSummary item : LiveDataTestUtil.getOrAwaitValue(
                app.exercises.observeLibrary(ExerciseFilter.none()))) {
            if (item.name().equals("Supino reto com barra")) exercise = item.id();
        }
        assertNotNull(exercise);
        return exercise;
    }

    @Test public void backWhileAddingCancelsTheQueuedSaveButKeepsTheDraftForAnotherTap() throws Exception {
        String id = template();
        ExerciseRepository exercises = new ExerciseRepository(db, app.users, delayed, app.clock);
        TemplateEditorViewModel vm = new TemplateEditorViewModel(app.templates, exercises,
                app.techniques, app.settings, app.ids, id);
        assertFalse(vm.hasUnsavedChanges());
        vm.addExercises(Collections.singletonList(benchId()));
        assertTrue(vm.hasUnsavedChanges());
        vm.setNotes("private draft");
        vm.save();
        vm.cancelDeferredSave(); // Back, before answering the discard dialog.
        drain();
        assertEquals(TemplateEditorState.Status.READY, vm.state().getValue().status());
        assertTrue(vm.hasUnsavedChanges());
        try (android.database.Cursor rows = db.query("SELECT notes FROM workout_template WHERE id = ?",
                new Object[]{id})) {
            assertTrue(rows.moveToFirst());
            assertTrue(rows.isNull(0));
        }
        // Keep editing, then explicitly save.
        vm.save();
        assertFalse(vm.hasUnsavedChanges());
        assertEquals("private draft", vm.state().getValue().notes());
    }

    @Test public void saveWaitsForAnAlreadyRequestedExercise() throws Exception {
        String exercise = benchId();
        TemplateRepository templates = new TemplateRepository(db, app.users, delayed, app.clock, app.ids);
        ExerciseRepository exercises = new ExerciseRepository(db, app.users, delayed, app.clock);
        TemplateEditorViewModel vm = new TemplateEditorViewModel(templates, exercises,
                app.techniques, app.settings, app.ids, null);
        vm.rename("Queued");
        vm.addExercises(Collections.singletonList(exercise));
        vm.save();
        vm.save();
        assertEquals(1, callbacks.size());
        callbacks.remove().run(); // exercise read, then save is submitted
        assertEquals(TemplateEditorState.Status.SAVING, vm.state().getValue().status());
        drain();
        assertEquals(1, vm.state().getValue().exercises().size());
        assertFalse(vm.hasUnsavedChanges());
        assertEquals("Queued", LiveDataTestUtil.getOrAwaitValue(app.templates.observeTemplates())
                .get(0).name());
    }
}
