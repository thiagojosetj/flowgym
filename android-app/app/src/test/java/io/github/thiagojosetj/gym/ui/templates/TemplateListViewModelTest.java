package io.github.thiagojosetj.gym.ui.templates;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;

import android.content.Context;

import androidx.arch.core.executor.testing.InstantTaskExecutorRule;
import androidx.test.core.app.ApplicationProvider;
import androidx.test.ext.junit.runners.AndroidJUnit4;

import org.junit.After;
import org.junit.Before;
import org.junit.Rule;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.annotation.Config;

import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;

import io.github.thiagojosetj.gym.AppContainer;
import io.github.thiagojosetj.gym.core.AppExecutors;
import io.github.thiagojosetj.gym.core.Event;
import io.github.thiagojosetj.gym.data.local.AppDatabase;
import io.github.thiagojosetj.gym.data.repository.ActiveSessionRepository;
import io.github.thiagojosetj.gym.data.repository.TemplateRepository;
import io.github.thiagojosetj.gym.domain.library.ExerciseFilter;
import io.github.thiagojosetj.gym.domain.library.ExerciseSummary;
import io.github.thiagojosetj.gym.domain.model.RepRange;
import io.github.thiagojosetj.gym.domain.template.ExerciseRef;
import io.github.thiagojosetj.gym.domain.template.TemplateDefaults;
import io.github.thiagojosetj.gym.domain.template.TemplateDraft;
import io.github.thiagojosetj.gym.service.RoutineReminderScheduler;
import io.github.thiagojosetj.gym.testutil.LiveDataTestUtil;
import io.github.thiagojosetj.gym.testutil.TestContainers;
import io.github.thiagojosetj.gym.testutil.TestGymApplication;

@RunWith(AndroidJUnit4.class)
@Config(application = TestGymApplication.class, qualifiers = "pt-rBR-w411dp-h891dp")
public class TemplateListViewModelTest {

    @Rule
    public InstantTaskExecutorRule instantTaskExecutorRule = new InstantTaskExecutorRule();

    private AppDatabase database;
    private AppContainer app;
    private List<Runnable> queue;
    private TemplateListViewModel viewModel;
    private String templateId;

    @Before
    public void setUp() throws Exception {
        Context context = ApplicationProvider.getApplicationContext();
        database = TestContainers.inMemoryDatabase(context);
        app = TestContainers.create(context, database);
        app.start();

        String exerciseId = null;
        for (ExerciseSummary summary
                : LiveDataTestUtil.getOrAwaitValue(app.exercises.observeLibrary(ExerciseFilter.none()))) {
            if ("Supino reto com barra".equals(summary.name())) {
                exerciseId = summary.id();
                break;
            }
        }
        assertNotNull(exerciseId);
        AtomicReference<List<ExerciseRef>> refs = new AtomicReference<>();
        app.exercises.loadRefs(Collections.singletonList(exerciseId), refs::set, this::fail);
        TemplateDraft draft = TemplateDraft.newTemplate(app.ids);
        draft.rename("Treino Push");
        draft.addExercises(refs.get(), new TemplateDefaults(3, RepRange.exactly(10), 40, 90));
        AtomicReference<String> tplRef = new AtomicReference<>();
        app.templates.save(draft, tplRef::set, this::fail);
        templateId = tplRef.get();

        queue = new ArrayList<>();
        AppExecutors queuedExecutors = new AppExecutors(queue::add, Runnable::run);
        TemplateRepository queuedTemplates = new TemplateRepository(
                database, app.users, queuedExecutors, TestContainers.FIXED_CLOCK, app.ids);
        RoutineReminderScheduler queuedReminders = new RoutineReminderScheduler(
                database, TestContainers.FIXED_CLOCK, () -> ZoneOffset.UTC,
                queuedExecutors, RoutineReminderScheduler.noOpGateway());
        ActiveSessionRepository queuedSessions = new ActiveSessionRepository(
                database, app.users, app.personalRecords, app.achievements,
                queuedReminders, app.syncScheduler, queuedExecutors,
                TestContainers.FIXED_CLOCK, () -> ZoneOffset.UTC, app.ids);

        viewModel = new TemplateListViewModel(queuedTemplates, queuedSessions);
    }

    @After
    public void tearDown() {
        database.close();
    }

    @Test
    public void blocksConcurrentActionsAndReleasesAfterSuccessConflictAndError() {
        List<Event<TemplateListViewModel.Message>> messages = new ArrayList<>();
        List<Event<TemplateListViewModel.ArchiveChange>> archiveChanges = new ArrayList<>();
        List<Event<String>> startedSessions = new ArrayList<>();
        viewModel.messages().observeForever(messages::add);
        viewModel.archiveChanges().observeForever(archiveChanges::add);
        viewModel.startedSession().observeForever(startedSessions::add);

        // Concurrent duplicate, setArchived and delete while duplicate is in flight are ignored.
        viewModel.duplicate(templateId, " (cópia)");
        viewModel.duplicate(templateId, " (cópia)");
        viewModel.setArchived(templateId, true, true);
        viewModel.delete(templateId);
        assertEquals(1, queue.size());

        queue.remove(0).run();
        assertEquals(1, messages.size());
        assertEquals(TemplateListViewModel.Message.DUPLICATED, messages.get(0).peek());

        // Start session -> succeeds and releases actionBusy.
        viewModel.startSession(templateId);
        viewModel.setArchived(templateId, true, true);
        assertEquals(1, queue.size());

        queue.remove(0).run();
        assertEquals(1, startedSessions.size());

        // Starting again hits ActiveSessionExistsException (ALREADY_TRAINING) and releases lock.
        viewModel.startSession(templateId);
        assertEquals(1, queue.size());
        queue.remove(0).run();
        assertEquals(2, messages.size());
        assertEquals(TemplateListViewModel.Message.ALREADY_TRAINING, messages.get(1).peek());
        assertEquals(2, startedSessions.size());

        // Failing duplicate throws TemplateNotFoundException and releases lock so archive succeeds.
        viewModel.duplicate("missing-template", " (cópia)");
        assertEquals(1, queue.size());
        queue.remove(0).run();
        assertEquals(3, messages.size());
        assertEquals(TemplateListViewModel.Message.FAILED, messages.get(2).peek());

        viewModel.setArchived(templateId, true, true);
        assertEquals(1, queue.size());
        queue.remove(0).run();
        assertEquals(1, archiveChanges.size());
    }

    private void fail(Throwable error) {
        throw new AssertionError(error);
    }
}
