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
import io.github.thiagojosetj.gym.data.local.entity.RoutineEntity;
import io.github.thiagojosetj.gym.domain.achievement.AchievementProgress;
import io.github.thiagojosetj.gym.domain.achievement.UnlockedBadge;
import io.github.thiagojosetj.gym.domain.library.ExerciseFilter;
import io.github.thiagojosetj.gym.domain.library.ExerciseSummary;
import io.github.thiagojosetj.gym.domain.model.RepRange;
import io.github.thiagojosetj.gym.domain.model.SideMode;
import io.github.thiagojosetj.gym.domain.model.Weight;
import io.github.thiagojosetj.gym.domain.model.WeightUnit;
import io.github.thiagojosetj.gym.domain.routine.RoutineKind;
import io.github.thiagojosetj.gym.domain.session.ActiveSession;
import io.github.thiagojosetj.gym.domain.session.LoggedSet;
import io.github.thiagojosetj.gym.domain.session.SessionDetail;
import io.github.thiagojosetj.gym.domain.session.SessionSummary;
import io.github.thiagojosetj.gym.domain.session.SetValues;
import io.github.thiagojosetj.gym.domain.technique.TechniqueCatalog;
import io.github.thiagojosetj.gym.domain.technique.TechniqueScope;
import io.github.thiagojosetj.gym.domain.technique.TrainingTechnique;
import io.github.thiagojosetj.gym.domain.template.ExercisePlanUpdate;
import io.github.thiagojosetj.gym.domain.template.ExerciseRef;
import io.github.thiagojosetj.gym.domain.template.SetSpec;
import io.github.thiagojosetj.gym.domain.template.TemplateDefaults;
import io.github.thiagojosetj.gym.domain.template.TemplateDraft;
import io.github.thiagojosetj.gym.testutil.LiveDataTestUtil;
import io.github.thiagojosetj.gym.testutil.MutableClock;
import io.github.thiagojosetj.gym.testutil.TestContainers;

/**
 * Persistence, finish-time unlocking, Q5 non-revocation on delete, and exercise-technique
 * snapshotting (PRODUCT_SPEC §13, §18 Q5, Phase 2 PIR/PIV).
 */
@RunWith(AndroidJUnit4.class)
public class AchievementRepositoryTest {

    @Rule
    public InstantTaskExecutorRule instantTaskExecutorRule = new InstantTaskExecutorRule();

    private static final String BENCH = "Supino reto com barra";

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
    public void startSeedsBundledDefinitionsIdempotently() {
        app.achievements.ensureDefinitionsSync();
        app.achievements.ensureDefinitionsSync();

        List<AchievementProgress> list = app.achievements.loadProgressSync();
        assertEquals(BundledAchievements.definitions().size(), list.size());
        for (AchievementProgress item : list) {
            assertEquals(0L, item.currentValue());
            assertTrue(item.unlockedTiers().isEmpty());
        }
    }

    @Test
    public void finishingSessionsUnlocksAndPreservesAchievementsOnDelete() throws Exception {
        SessionResult first = performWorkout(BENCH, 60d, 10);
        assertTrue(first.summary().hasUnlockedAchievements());
        assertTrue(containsCode(first.summary().unlockedAchievements(), "Habitual na academia", 1));
        assertTrue(containsCode(first.summary().unlockedAchievements(), "Supino de ferro", 1));
        assertFalse(containsCode(first.summary().unlockedAchievements(), "Quebra-recordes", 1));

        SessionDetail firstDetail = loadDetail(first.sessionId());
        assertEquals(first.summary().unlockedAchievements().size(),
                firstDetail.summary().unlockedAchievements().size());

        // Second session breaks a non-baseline PR and hits 80 kg (Prata on Supino de ferro).
        clock.advanceMinutes(60 * 24);
        SessionResult second = performWorkout(BENCH, 80d, 10);
        assertTrue(containsCode(second.summary().unlockedAchievements(), "Quebra-recordes", 1));
        assertTrue(containsCode(second.summary().unlockedAchievements(), "Supino de ferro", 2));
        // EXP_SESSIONS Bronze was already unlocked in session 1 and must not unlock twice.
        assertFalse(containsCode(second.summary().unlockedAchievements(), "Habitual na academia", 1));

        // Soft-deleting the second session updates current stats but NEVER revokes unlocked tiers (Q5).
        AtomicReference<Boolean> deleted = new AtomicReference<>(false);
        app.history.delete(second.sessionId(), deleted::set, this::fail);
        assertTrue(deleted.get());

        List<AchievementProgress> afterDelete = app.achievements.loadProgressSync();
        AchievementProgress benchProgress = findByCode(afterDelete, "STR_BENCH_BAR");
        assertEquals(60_000L, benchProgress.currentValue());
        assertEquals(2, benchProgress.unlockedTiers().size());
        assertEquals(2, benchProgress.highestUnlockedLevel());

        AchievementProgress prProgress = findByCode(afterDelete, "REC_PRS");
        assertEquals(0L, prProgress.currentValue());
        assertEquals(1, prProgress.unlockedTiers().size());
    }

    @Test
    public void corruptActiveRoutineDoesNotBlockWorkoutFinishOrAchievementProgress() throws Exception {
        RoutineEntity corrupt = new RoutineEntity();
        corrupt.id = "corrupt-routine-1";
        corrupt.ownerUserId = app.users.requireCurrentUserId();
        corrupt.name = "Corrompida";
        corrupt.kind = RoutineKind.WEEKLY;
        corrupt.anchorDate = "not-a-date";
        corrupt.isActive = true;
        corrupt.createdAt = clock.millis();
        corrupt.updatedAt = clock.millis();
        database.routineDao().insertRoutine(corrupt);

        SessionResult result = performWorkout(BENCH, 60d, 10);
        assertTrue(containsCode(result.summary().unlockedAchievements(), "Habitual na academia", 1));
        assertTrue(containsCode(result.summary().unlockedAchievements(), "Supino de ferro", 1));

        List<AchievementProgress> progress = app.achievements.loadProgressSync();
        assertEquals(BundledAchievements.definitions().size(), progress.size());
    }

    @Test
    public void exerciseTechniquePersistsInTemplateAndSnapshotsOntoSession() throws Exception {
        TechniqueCatalog catalog = LiveDataTestUtil.getOrAwaitValue(app.techniques.observeCatalog());
        TrainingTechnique pir = catalog.ofScope(TechniqueScope.EXERCISE).stream()
                .filter(t -> "PIR".equals(t.code()))
                .findFirst()
                .orElseThrow();

        String exerciseId = idOf(BENCH);
        AtomicReference<List<ExerciseRef>> refs = new AtomicReference<>();
        app.exercises.loadRefs(Collections.singletonList(exerciseId), refs::set, this::fail);

        TemplateDraft draft = TemplateDraft.newTemplate(app.ids);
        draft.rename("Pirâmide");
        draft.addExercises(refs.get(), new TemplateDefaults(4, RepRange.between(6, 12), 40, 90));
        String teId = draft.exercises().get(0).id();
        List<SetSpec> specs = new java.util.ArrayList<>(4);
        Weight w = Weight.of(40d, WeightUnit.KILOGRAM);
        RepRange r = RepRange.between(6, 12);
        for (int i = 0; i < 4; i++) {
            specs.add(SetSpec.of(r, w, null));
        }
        assertTrue(draft.updateExercisePlan(teId,
                new ExercisePlanUpdate(specs, 90, null, SideMode.COMBINED, pir.id()),
                catalog).isEmpty());

        AtomicReference<String> templateId = new AtomicReference<>();
        app.templates.save(draft, templateId::set, this::fail);

        AtomicReference<TemplateDraft> reloaded = new AtomicReference<>();
        app.templates.loadDraft(templateId.get(), reloaded::set, this::fail);
        assertEquals(pir.id(), reloaded.get().exercises().get(0).techniqueId());

        AtomicReference<String> sessionId = new AtomicReference<>();
        app.activeSessions.startFromTemplate(templateId.get(), sessionId::set, this::fail);
        AtomicReference<ActiveSession> session = new AtomicReference<>();
        app.activeSessions.loadSession(sessionId.get(), session::set, this::fail);
        assertEquals(pir.id(), session.get().exercises().get(0).techniqueId());
        assertEquals("PIR", session.get().exercises().get(0).techniqueCode());
    }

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

    private SessionDetail loadDetail(String sessionId) {
        AtomicReference<SessionDetail> detail = new AtomicReference<>();
        app.history.loadDetail(sessionId, detail::set, this::fail);
        assertNotNull(detail.get());
        return detail.get();
    }

    private static boolean containsCode(List<UnlockedBadge> badges, String defName, int level) {
        for (UnlockedBadge badge : badges) {
            if (defName.equals(badge.definitionName()) && badge.level() == level) {
                return true;
            }
        }
        return false;
    }

    private static AchievementProgress findByCode(List<AchievementProgress> list, String code) {
        return list.stream()
                .filter(p -> code.equals(p.definition().code()))
                .findFirst()
                .orElseThrow();
    }

    private void fail(Throwable error) {
        throw new AssertionError(error);
    }
}
