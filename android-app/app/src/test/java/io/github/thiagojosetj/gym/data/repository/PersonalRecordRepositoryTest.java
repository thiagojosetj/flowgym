package io.github.thiagojosetj.gym.data.repository;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import android.content.Context;

import androidx.arch.core.executor.testing.InstantTaskExecutorRule;
import androidx.test.core.app.ApplicationProvider;
import androidx.test.ext.junit.runners.AndroidJUnit4;

import org.junit.After;
import org.junit.Before;
import org.junit.Rule;
import org.junit.Test;
import org.junit.runner.RunWith;

import java.util.Collections;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;

import io.github.thiagojosetj.gym.AppContainer;
import io.github.thiagojosetj.gym.data.local.AppDatabase;
import io.github.thiagojosetj.gym.domain.library.ExerciseFilter;
import io.github.thiagojosetj.gym.domain.library.ExerciseSummary;
import io.github.thiagojosetj.gym.domain.model.LoadBasis;
import io.github.thiagojosetj.gym.domain.model.RepRange;
import io.github.thiagojosetj.gym.domain.model.Weight;
import io.github.thiagojosetj.gym.domain.model.WeightUnit;
import io.github.thiagojosetj.gym.domain.progress.PersonalRecordEntry;
import io.github.thiagojosetj.gym.domain.progress.PersonalRecordType;
import io.github.thiagojosetj.gym.domain.session.ActiveSession;
import io.github.thiagojosetj.gym.domain.session.LoggedSet;
import io.github.thiagojosetj.gym.domain.session.SessionDetail;
import io.github.thiagojosetj.gym.domain.session.SessionSummary;
import io.github.thiagojosetj.gym.domain.session.SetValues;
import io.github.thiagojosetj.gym.domain.template.ExerciseRef;
import io.github.thiagojosetj.gym.domain.template.TemplateDefaults;
import io.github.thiagojosetj.gym.domain.template.TemplateDraft;
import io.github.thiagojosetj.gym.testutil.LiveDataTestUtil;
import io.github.thiagojosetj.gym.testutil.MutableClock;
import io.github.thiagojosetj.gym.testutil.TestContainers;

/**
 * Persistence, finish-time derivation, soft-delete recalculation, and user isolation of
 * {@code personal_record} (PRODUCT_SPEC §10).
 */
@RunWith(AndroidJUnit4.class)
public class PersonalRecordRepositoryTest {

    @Rule
    public InstantTaskExecutorRule instantTaskExecutorRule = new InstantTaskExecutorRule();

    private static final String BENCH = "Supino reto com barra";
    private static final String DUMBBELL_BENCH = "Supino reto com halteres";

    private AppDatabase database;
    private AppContainer app;
    private MutableClock clock;

    @Before
    public void setUp() {
        Context context = ApplicationProvider.getApplicationContext();
        database = TestContainers.inMemoryDatabase();
        clock = MutableClock.at("2026-09-21T10:00:00Z");
        app = TestContainers.create(context, database, clock);
        app.start();
    }

    @After
    public void tearDown() {
        database.close();
    }

    @Test
    public void finishingFirstSessionPersistsBaselinesWithZeroCelebratedAchievedRecords()
            throws Exception {
        String exerciseId = idOf(BENCH);
        SessionResult first = performWorkout(BENCH, 40d, 10);

        assertFalse("baseline must never be celebrated in finish summary",
                first.summary().hasAchievedRecords());
        SessionDetail detail = loadDetail(first.sessionId());
        assertTrue(detail.achievedRecords().isEmpty());

        List<PersonalRecordEntry> stored = historyOf(exerciseId);
        assertEquals(4, stored.size());
        for (PersonalRecordEntry entry : stored) {
            assertTrue(entry.isBaseline());
        }
    }

    @Test
    public void beatingRecordsAppendsMilestonesWithoutTouchingEarlierRows() throws Exception {
        String exerciseId = idOf(BENCH);
        SessionResult first = performWorkout(BENCH, 40d, 10);
        String firstWeightId = findType(historyOf(exerciseId), PersonalRecordType.MAX_WEIGHT).id();

        clock.advanceDays(7);
        SessionResult second = performWorkout(BENCH, 50d, 10);

        assertTrue(second.summary().hasAchievedRecords());
        assertEquals(3, second.summary().achievedRecords().size());
        assertTrue(loadDetail(second.sessionId()).hasPersonalRecordForExercise(exerciseId));

        // Ties in session 3 produce zero achieved records.
        clock.advanceDays(7);
        SessionResult third = performWorkout(BENCH, 50d, 10);
        assertFalse("tie must not produce PR", third.summary().hasAchievedRecords());

        List<PersonalRecordEntry> stored = historyOf(exerciseId);
        assertEquals("earlier PR row UUID must remain untouched", firstWeightId,
                stored.stream()
                        .filter(e -> first.sessionId().equals(e.sessionId())
                                && e.recordType() == PersonalRecordType.MAX_WEIGHT)
                        .findFirst().orElseThrow().id());
    }

    @Test
    public void dumbbellRecordsPreservePerImplementBasisAcrossPersistence() throws Exception {
        String exerciseId = idOf(DUMBBELL_BENCH);
        performWorkout(DUMBBELL_BENCH, 20d, 10);
        clock.advanceDays(7);
        SessionResult second = performWorkout(DUMBBELL_BENCH, 22d, 10);

        PersonalRecordEntry achieved = second.summary().achievedRecords().stream()
                .filter(e -> e.recordType() == PersonalRecordType.MAX_WEIGHT)
                .findFirst().orElseThrow();
        assertEquals(LoadBasis.PER_IMPLEMENT, achieved.loadBasis());
        assertTrue(achieved.isLoadPerImplement());

        List<PersonalRecordEntry> stored = historyOf(exerciseId);
        assertTrue(stored.stream()
                .filter(e -> e.recordType() == PersonalRecordType.MAX_WEIGHT)
                .allMatch(PersonalRecordEntry::isLoadPerImplement));
    }

    @Test
    public void deletingASessionRecalculatesRecordsAndPromotesSubsequentSessions() throws Exception {
        String exerciseId = idOf(BENCH);
        SessionResult first = performWorkout(BENCH, 40d, 10);
        clock.advanceDays(7);
        SessionResult second = performWorkout(BENCH, 60d, 10);
        clock.advanceDays(7);
        SessionResult third = performWorkout(BENCH, 50d, 10);

        // Before deletion, session 3 beat nothing because session 2 lifted 60 kg.
        assertFalse(third.summary().hasAchievedRecords());

        AtomicReference<Boolean> deleted = new AtomicReference<>();
        app.history.delete(second.sessionId(), deleted::set, this::fail);
        assertTrue(Boolean.TRUE.equals(deleted.get()));

        // After deleting session 2, session 3 now beats session 1's 40 kg!
        SessionDetail thirdDetail = loadDetail(third.sessionId());
        assertTrue(thirdDetail.hasPersonalRecordForExercise(exerciseId));
        assertEquals(50_000L, thirdDetail.achievedRecords().stream()
                .filter(e -> e.recordType() == PersonalRecordType.MAX_WEIGHT)
                .findFirst().orElseThrow().value());

        // Now delete session 1 as well: session 3 becomes the baseline.
        app.history.delete(first.sessionId(), deleted::set, this::fail);
        assertTrue(Boolean.TRUE.equals(deleted.get()));
        assertTrue(loadDetail(third.sessionId()).achievedRecords().isEmpty());
        assertTrue(historyOf(exerciseId).stream().allMatch(PersonalRecordEntry::isBaseline));
    }

    @Test
    public void recalculateAllRebuildsExactHistoryAndDiscardedSessionCreatesNoRecords()
            throws Exception {
        String exerciseId = idOf(BENCH);
        performWorkout(BENCH, 40d, 10);
        clock.advanceDays(7);
        performWorkout(BENCH, 45d, 10);

        // Discarded workout at 200 kg must never create any PR rows.
        String tpl = createTemplate("Descartado", BENCH);
        AtomicReference<String> discardedId = new AtomicReference<>();
        app.activeSessions.startFromTemplate(tpl, discardedId::set, this::fail);
        AtomicReference<ActiveSession> active = new AtomicReference<>();
        app.activeSessions.loadSession(discardedId.get(), active::set, this::fail);
        app.activeSessions.confirmSet(discardedId.get(),
                active.get().exercises().get(0).sets().get(0).id(),
                new SetValues(Weight.of(200, WeightUnit.KILOGRAM), 10, null, null, null),
                () -> { }, this::fail);
        AtomicReference<Boolean> discarded = new AtomicReference<>(false);
        app.activeSessions.discard(discardedId.get(), () -> discarded.set(true), this::fail);
        assertTrue(discarded.get());

        List<PersonalRecordEntry> before = historyOf(exerciseId);
        assertTrue(before.stream().noneMatch(e -> e.value() == 200_000L));

        database.getOpenHelper().getWritableDatabase().execSQL("DELETE FROM personal_record");
        assertTrue(historyOf(exerciseId).isEmpty());

        AtomicReference<Boolean> rebuilt = new AtomicReference<>(false);
        app.personalRecords.recalculateAll(() -> rebuilt.set(true), this::fail);
        assertTrue(rebuilt.get());

        List<PersonalRecordEntry> after = historyOf(exerciseId);
        assertEquals(before.size(), after.size());
        for (int i = 0; i < before.size(); i++) {
            assertEquals(before.get(i).recordType(), after.get(i).recordType());
            assertEquals(before.get(i).value(), after.get(i).value());
            assertEquals(before.get(i).isBaseline(), after.get(i).isBaseline());
            assertEquals(before.get(i).sessionId(), after.get(i).sessionId());
        }
    }

    @Test
    public void recordsAreIsolatedByOwnerUserId() throws Exception {
        String exerciseId = idOf(BENCH);
        performWorkout(BENCH, 40d, 10);
        clock.advanceDays(7);
        performWorkout(BENCH, 50d, 10);

        assertFalse(historyOf(exerciseId).isEmpty());

        // Switch active user to a brand-new user; the previous user's records must not appear.
        database.getOpenHelper().getWritableDatabase().execSQL(
                "INSERT INTO user_profile (id, is_local, created_at, updated_at)"
                        + " VALUES ('other-user', 1, 0, 0)");
        database.getOpenHelper().getWritableDatabase().execSQL(
                "UPDATE app_metadata SET meta_value = 'other-user'"
                        + " WHERE meta_key = 'current_user_id'");

        assertTrue(historyOf(exerciseId).isEmpty());
    }

    @Test
    public void daoReadExcludesRecordsWhoseSessionWasSoftDeletedEvenBeforeRecalculation()
            throws Exception {
        String exerciseId = idOf(BENCH);
        SessionResult first = performWorkout(BENCH, 40d, 10);
        assertFalse(historyOf(exerciseId).isEmpty());

        database.sessionDao().softDeleteSession(first.sessionId(), clock.millis());
        assertTrue(historyOf(exerciseId).isEmpty());
    }

    @Test
    public void countByExerciseIgnoresPersonalRecordsBelongingToSoftDeletedSessions()
            throws Exception {
        String exerciseId = idOf(BENCH);
        String userId = app.users.requireCurrentUserId();
        SessionResult first = performWorkout(BENCH, 40d, 10);
        assertEquals(4, database.personalRecordDao().countByExercise(userId, exerciseId));

        database.getOpenHelper().getWritableDatabase().execSQL(
                "UPDATE workout_session SET deleted_at = 999999 WHERE id = '" + first.sessionId() + "'");
        assertEquals(0, database.personalRecordDao().countByExercise(userId, exerciseId));
    }

    // ------------------------------------------------------------------ helpers

    private record SessionResult(String sessionId, SessionSummary summary) {
    }

    private SessionResult performWorkout(String exerciseName, double kilos, int reps)
            throws Exception {
        String templateId = createTemplate("Treino " + exerciseName, exerciseName);
        AtomicReference<String> sessionId = new AtomicReference<>();
        app.activeSessions.startFromTemplate(templateId, sessionId::set, this::fail);
        AtomicReference<ActiveSession> session = new AtomicReference<>();
        app.activeSessions.loadSession(sessionId.get(), session::set, this::fail);
        for (LoggedSet set : session.get().exercises().get(0).sets()) {
            AtomicReference<Boolean> done = new AtomicReference<>(false);
            app.activeSessions.confirmSet(sessionId.get(), set.id(),
                    new SetValues(Weight.of(kilos, WeightUnit.KILOGRAM), reps, null, null, null),
                    () -> done.set(true), this::fail);
            assertTrue(done.get());
        }
        AtomicReference<SessionSummary> summary = new AtomicReference<>();
        app.activeSessions.finish(sessionId.get(), summary::set, this::fail);
        assertNotNull(summary.get());
        return new SessionResult(sessionId.get(), summary.get());
    }

    private String createTemplate(String name, String exerciseName) throws Exception {
        String exerciseId = idOf(exerciseName);
        AtomicReference<List<ExerciseRef>> refs = new AtomicReference<>();
        app.exercises.loadRefs(Collections.singletonList(exerciseId), refs::set, this::fail);
        TemplateDraft draft = TemplateDraft.newTemplate(app.ids);
        draft.rename(name);
        draft.addExercises(refs.get(), new TemplateDefaults(3, RepRange.exactly(10), 40, 90));
        AtomicReference<String> id = new AtomicReference<>();
        app.templates.save(draft, id::set, this::fail);
        return id.get();
    }

    private String idOf(String exerciseName) throws Exception {
        for (ExerciseSummary summary : LiveDataTestUtil.getOrAwaitValue(
                app.exercises.observeLibrary(ExerciseFilter.none()))) {
            if (summary.name().equals(exerciseName)) {
                return summary.id();
            }
        }
        throw new AssertionError("Missing exercise " + exerciseName);
    }

    private List<PersonalRecordEntry> historyOf(String exerciseId) {
        AtomicReference<List<PersonalRecordEntry>> result = new AtomicReference<>();
        app.personalRecords.loadByExercise(exerciseId, result::set, this::fail);
        assertNotNull(result.get());
        return result.get();
    }

    private SessionDetail loadDetail(String sessionId) {
        AtomicReference<SessionDetail> detail = new AtomicReference<>();
        app.history.loadDetail(sessionId, detail::set, this::fail);
        assertNotNull(detail.get());
        return detail.get();
    }

    private static PersonalRecordEntry findType(List<PersonalRecordEntry> list,
                                                  PersonalRecordType type) {
        return list.stream().filter(e -> e.recordType() == type).findFirst().orElseThrow();
    }

    private void fail(Throwable error) {
        throw new AssertionError(error);
    }
}
