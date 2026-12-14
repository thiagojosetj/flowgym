package io.github.thiagojosetj.gym.ui.history;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;

import android.content.Context;
import android.database.Cursor;

import androidx.arch.core.executor.testing.InstantTaskExecutorRule;
import androidx.test.core.app.ApplicationProvider;
import androidx.test.ext.junit.runners.AndroidJUnit4;

import org.junit.After;
import org.junit.Before;
import org.junit.Rule;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.annotation.Config;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;

import io.github.thiagojosetj.gym.AppContainer;
import io.github.thiagojosetj.gym.core.Event;
import io.github.thiagojosetj.gym.data.local.AppDatabase;
import io.github.thiagojosetj.gym.domain.library.ExerciseFilter;
import io.github.thiagojosetj.gym.domain.library.ExerciseSummary;
import io.github.thiagojosetj.gym.domain.model.RepRange;
import io.github.thiagojosetj.gym.domain.model.Weight;
import io.github.thiagojosetj.gym.domain.model.WeightUnit;
import io.github.thiagojosetj.gym.domain.session.ActiveSession;
import io.github.thiagojosetj.gym.domain.session.SetValues;
import io.github.thiagojosetj.gym.domain.template.ExerciseRef;
import io.github.thiagojosetj.gym.domain.template.TemplateDefaults;
import io.github.thiagojosetj.gym.domain.template.TemplateDraft;
import io.github.thiagojosetj.gym.testutil.LiveDataTestUtil;
import io.github.thiagojosetj.gym.testutil.MutableClock;
import io.github.thiagojosetj.gym.testutil.TestContainers;
import io.github.thiagojosetj.gym.testutil.TestGymApplication;

@RunWith(AndroidJUnit4.class)
@Config(application = TestGymApplication.class, qualifiers = "pt-rBR-w411dp-h891dp")
public class SessionDetailViewModelTest {

    @Rule
    public InstantTaskExecutorRule instantTaskExecutorRule = new InstantTaskExecutorRule();

    private AppDatabase database;
    private MutableClock clock;
    private AppContainer app;

    @Before
    public void setUp() {
        Context context = ApplicationProvider.getApplicationContext();
        database = TestContainers.inMemoryDatabase(context);
        clock = MutableClock.at("2026-09-21T10:00:00Z");
        app = TestContainers.create(context, database, clock);
        app.start();
    }

    @After
    public void tearDown() {
        database.close();
    }

    @Test
    public void rejectsOutOfRangeRatingWithoutThrowingOrCorruptingStateAndSkipsNoOpSameRating()
            throws Exception {
        String sessionId = performAndFinishWorkout();
        app.history.rate(sessionId, 4, ok -> { }, err -> { throw new AssertionError(err); });
        long initialUpdatedAt = updatedAtOf(sessionId);

        SessionDetailViewModel vm = new SessionDetailViewModel(app.history, app.settings, sessionId);
        List<Event<Boolean>> failures = new ArrayList<>();
        vm.ratingFailures().observeForever(failures::add);
        SessionDetailViewModel.State loaded = LiveDataTestUtil.getOrAwaitValue(vm.state());
        assertNotNull(loaded.detail());
        assertEquals(Integer.valueOf(4), loaded.detail().rating());

        // Out-of-range rating must surface ratingFailures without throwing or wiping stored rating.
        vm.rate(99);
        assertEquals(1, failures.size());
        assertEquals(Integer.valueOf(4), vm.state().getValue().detail().rating());

        // Tapping the same rating already stored must avoid a redundant DB write & timestamp bump.
        clock.advanceMinutes(10);
        vm.rate(4);
        assertEquals(initialUpdatedAt, updatedAtOf(sessionId));
    }

    private String performAndFinishWorkout() throws Exception {
        List<ExerciseSummary> library = LiveDataTestUtil.getOrAwaitValue(
                app.exercises.observeLibrary(ExerciseFilter.none()));
        AtomicReference<List<ExerciseRef>> refs = new AtomicReference<>();
        app.exercises.loadRefs(Collections.singletonList(library.get(0).id()), refs::set,
                err -> { throw new AssertionError(err); });
        TemplateDraft draft = TemplateDraft.newTemplate(app.ids);
        draft.rename("Push A");
        draft.addExercises(refs.get(), new TemplateDefaults(1, RepRange.exactly(10), 40, 60));
        AtomicReference<String> templateId = new AtomicReference<>();
        app.templates.save(draft, templateId::set, err -> { throw new AssertionError(err); });
        AtomicReference<String> sessionId = new AtomicReference<>();
        app.activeSessions.startFromTemplate(templateId.get(), sessionId::set,
                err -> { throw new AssertionError(err); });
        AtomicReference<ActiveSession> session = new AtomicReference<>();
        app.activeSessions.loadSession(sessionId.get(), session::set,
                err -> { throw new AssertionError(err); });
        String setId = session.get().exercises().get(0).sets().get(0).id();
        app.activeSessions.confirmSet(sessionId.get(), setId,
                new SetValues(Weight.of(40, WeightUnit.KILOGRAM), 10, null, null, null),
                () -> { }, err -> { throw new AssertionError(err); });
        app.activeSessions.finish(sessionId.get(), summary -> { },
                err -> { throw new AssertionError(err); });
        return sessionId.get();
    }

    private long updatedAtOf(String sessionId) {
        try (Cursor c = database.getOpenHelper().getReadableDatabase()
                .query("SELECT updated_at FROM workout_session WHERE id = '" + sessionId + "'")) {
            c.moveToFirst();
            return c.getLong(0);
        }
    }
}
