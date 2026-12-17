package io.github.thiagojosetj.gym.ui.home;

import androidx.annotation.Nullable;
import androidx.lifecycle.LiveData;
import androidx.lifecycle.MutableLiveData;
import androidx.lifecycle.Transformations;
import androidx.lifecycle.ViewModel;

import java.time.Clock;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.Collections;
import java.util.List;
import java.util.Map;

import io.github.thiagojosetj.gym.R;
import io.github.thiagojosetj.gym.core.Event;
import io.github.thiagojosetj.gym.data.repository.ActiveSessionRepository;
import io.github.thiagojosetj.gym.data.repository.GoalRepository;
import io.github.thiagojosetj.gym.data.repository.RoutineRepository;
import io.github.thiagojosetj.gym.data.repository.TemplateRepository;
import io.github.thiagojosetj.gym.domain.routine.RoutineAdjustment;
import io.github.thiagojosetj.gym.domain.routine.SchedulePreview;
import io.github.thiagojosetj.gym.domain.session.SessionHeader;
import io.github.thiagojosetj.gym.domain.template.TemplateSummary;
import io.github.thiagojosetj.gym.ui.common.Today;

/**
 * Coordinates Home's workout recovery banner, Next Workout actions with before/after schedule
 * previews (ROU-03), separated consistency/adherence metrics (§12.3), and weekly goals (ROU-05).
 */
public final class HomeViewModel extends ViewModel {

    public enum PreviewAction {
        ADVANCE,
        RESCHEDULE,
        SKIP,
        SUBSTITUTE
    }

    public record PendingPreview(
            PreviewAction action,
            String routineId,
            LocalDate today,
            int days,
            @Nullable String templateId,
            SchedulePreview preview,
            Map<String, String> templateNames) {
    }

    private final LiveData<Integer> templateCount;
    private final LiveData<List<TemplateSummary>> templateList;
    private final LiveData<SessionHeader> activeSession;
    private final LiveData<RoutineRepository.HomeDashboard> dashboard;

    private final ActiveSessionRepository sessions;
    private final RoutineRepository routines;
    private final GoalRepository goals;
    private final Clock clock;
    private final ZoneId zone;

    private final MutableLiveData<LocalDate> observedDay = new MutableLiveData<>();
    private final MutableLiveData<Event<String>> openedSession = new MutableLiveData<>();
    private final MutableLiveData<Event<Integer>> message = new MutableLiveData<>();
    private final MutableLiveData<Event<PendingPreview>> previewEvent = new MutableLiveData<>();
    private boolean actionBusy;
    private long previewGeneration;

    public HomeViewModel(TemplateRepository templates, ActiveSessionRepository sessions,
                         RoutineRepository routines, GoalRepository goals,
                         Clock clock, ZoneId zone) {
        this.templateCount = templates.observeTemplateCount();
        this.templateList = templates.observeTemplates();
        this.activeSession = sessions.observeActiveHeader();
        this.observedDay.setValue(Today.of(clock, zone));
        this.dashboard = Transformations.switchMap(observedDay,
                ignored -> routines.observeHomeDashboard());
        this.sessions = sessions;
        this.routines = routines;
        this.goals = goals;
        this.clock = clock;
        this.zone = zone;
    }

    public void refreshIfDayChanged() {
        LocalDate nowDay = Today.of(clock, zone);
        if (!nowDay.equals(observedDay.getValue())) {
            previewGeneration++;
            observedDay.setValue(nowDay);
        }
    }

    public LiveData<Integer> templateCount() {
        return templateCount;
    }

    public LiveData<List<TemplateSummary>> templates() {
        return templateList;
    }

    /**
     * The workout in progress, or null. The only source is the database: after the process was
     * killed there is no service and no flag left to ask (ACT-08).
     */
    public LiveData<SessionHeader> activeSession() {
        return activeSession;
    }

    public LiveData<RoutineRepository.HomeDashboard> dashboard() {
        return dashboard;
    }

    public LiveData<Event<String>> openedSession() {
        return openedSession;
    }

    public LiveData<Event<Integer>> message() {
        return message;
    }

    public LiveData<Event<PendingPreview>> previewEvent() {
        return previewEvent;
    }

    public void startPlanned(String routineId, LocalDate today, String templateId) {
        if (actionBusy) {
            return;
        }
        actionBusy = true;
        previewGeneration++;
        routines.startPlannedWorkout(routineId, today, templateId,
                sessionId -> {
                    actionBusy = false;
                    openedSession.setValue(new Event<>(sessionId));
                },
                this::handleStartError);
    }

    public void startExtraWorkout(String templateId) {
        if (actionBusy) {
            return;
        }
        actionBusy = true;
        previewGeneration++;
        sessions.startFromTemplate(templateId,
                sessionId -> {
                    actionBusy = false;
                    openedSession.setValue(new Event<>(sessionId));
                },
                this::handleStartError);
    }

    public void requestAdvancePreview(String routineId, LocalDate today, int daysUntil,
                                      String nextTemplateId) {
        RoutineAdjustment candidate = RoutineAdjustment.shift(
                "preview-advance", today, -daysUntil, clock.millis());
        requestPreview(PreviewAction.ADVANCE, routineId, today, -daysUntil,
                nextTemplateId, candidate);
    }

    public void requestReschedulePreview(String routineId, LocalDate today, int postponeDays) {
        RoutineAdjustment candidate = RoutineAdjustment.shift(
                "preview-reschedule", today, postponeDays, clock.millis());
        requestPreview(PreviewAction.RESCHEDULE, routineId, today, postponeDays, null, candidate);
    }

    public void requestSkipPreview(String routineId, LocalDate today) {
        RoutineAdjustment candidate = RoutineAdjustment.skip(
                "preview-skip", today, clock.millis());
        requestPreview(PreviewAction.SKIP, routineId, today, 0, null, candidate);
    }

    public void requestSubstitutePreview(String routineId, LocalDate today, String templateId) {
        RoutineAdjustment candidate = RoutineAdjustment.substitute(
                "preview-substitute", today, templateId, null, clock.millis());
        requestPreview(PreviewAction.SUBSTITUTE, routineId, today, 0, templateId, candidate);
    }

    public void confirmPending(PendingPreview pending) {
        if (pending == null || actionBusy) {
            return;
        }
        actionBusy = true;
        previewGeneration++;
        switch (pending.action()) {
            case ADVANCE -> routines.advanceAndStart(
                    pending.routineId(), pending.today(), Math.abs(pending.days()),
                    pending.templateId(),
                    sessionId -> {
                        actionBusy = false;
                        openedSession.setValue(new Event<>(sessionId));
                    },
                    this::handleStartError);
            case RESCHEDULE -> routines.recordShift(
                    pending.routineId(),
                    pending.today(),
                    pending.days(),
                    () -> actionBusy = false,
                    err -> {
                        actionBusy = false;
                        message.setValue(new Event<>(R.string.routine_error_action_failed));
                    });
            case SKIP -> routines.recordSkip(
                    pending.routineId(),
                    pending.today(),
                    () -> actionBusy = false,
                    err -> {
                        actionBusy = false;
                        message.setValue(new Event<>(R.string.routine_error_action_failed));
                    });
            case SUBSTITUTE -> routines.substituteAndStart(
                    pending.routineId(), pending.today(), pending.templateId(),
                    sessionId -> {
                        actionBusy = false;
                        openedSession.setValue(new Event<>(sessionId));
                    },
                    this::handleStartError);
        }
    }

    public void saveWeeklyGoal(int targetSessionsPerWeek) {
        if (actionBusy) {
            return;
        }
        actionBusy = true;
        goals.saveWeeklyGoal(targetSessionsPerWeek, Today.of(clock, zone), null,
                id -> actionBusy = false,
                err -> {
                    actionBusy = false;
                    message.setValue(new Event<>(R.string.routine_error_action_failed));
                });
    }

    public void clearWeeklyGoal() {
        if (actionBusy) {
            return;
        }
        actionBusy = true;
        goals.clearActiveWeeklyGoal(() -> actionBusy = false,
                err -> {
                    actionBusy = false;
                    message.setValue(new Event<>(R.string.routine_error_action_failed));
                });
    }

    private void requestPreview(PreviewAction action, String routineId, LocalDate today,
                                int days, @Nullable String templateId,
                                RoutineAdjustment candidate) {
        if (actionBusy) {
            return;
        }
        final long generation = ++previewGeneration;
        routines.previewAdjustment(routineId, candidate, today, today.plusDays(6),
                preview -> {
                    if (generation != previewGeneration) {
                        return;
                    }
                    RoutineRepository.HomeDashboard current = dashboard.getValue();
                    Map<String, String> names = current == null
                            ? Collections.emptyMap() : current.templateNames();
                    previewEvent.setValue(new Event<>(new PendingPreview(
                            action, routineId, today, days, templateId, preview, names)));
                },
                err -> {
                    if (generation != previewGeneration) {
                        return;
                    }
                    message.setValue(new Event<>(R.string.routine_error_action_failed));
                });
    }

    private void handleStartError(Throwable error) {
        actionBusy = false;
        if (error instanceof ActiveSessionRepository.ActiveSessionExistsException) {
            message.setValue(new Event<>(R.string.home_routine_active_session_conflict));
            return;
        }
        message.setValue(new Event<>(R.string.routine_error_action_failed));
    }
}
