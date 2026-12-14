package io.github.thiagojosetj.gym.service;

import android.content.Context;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.work.Worker;
import androidx.work.WorkerParameters;

import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.List;

import io.github.thiagojosetj.gym.AppContainer;
import io.github.thiagojosetj.gym.GymApplication;
import io.github.thiagojosetj.gym.R;
import io.github.thiagojosetj.gym.data.local.dao.RoutineDao;
import io.github.thiagojosetj.gym.data.local.entity.RoutineEntity;
import io.github.thiagojosetj.gym.data.local.entity.WorkoutTemplateEntity;
import io.github.thiagojosetj.gym.data.repository.RoutineMapper;
import io.github.thiagojosetj.gym.data.repository.SettingsRepository;
import io.github.thiagojosetj.gym.domain.routine.PlannedDay;
import io.github.thiagojosetj.gym.domain.routine.Routine;
import io.github.thiagojosetj.gym.domain.routine.RoutineAdjustment;
import io.github.thiagojosetj.gym.domain.routine.RoutineEngine;
import io.github.thiagojosetj.gym.domain.routine.RoutineReminderConfig;
import io.github.thiagojosetj.gym.domain.routine.RoutineSession;
import io.github.thiagojosetj.gym.ui.common.Today;

/**
 * Verifies the scheduled workout is still pending today and posts the reminder notification
 * before scheduling the next day's reminder (ROU-04, ADR-0044).
 */
public final class RoutineReminderWorker extends Worker {

    public RoutineReminderWorker(@NonNull Context context, @NonNull WorkerParameters params) {
        super(context, params);
    }

    @NonNull
    @Override
    public Result doWork() {
        Context appContext = getApplicationContext();
        if (!(appContext instanceof GymApplication gymApp)) {
            return Result.failure();
        }
        AppContainer container = gymApp.container();
        String routineId = getInputData().getString(RoutineReminderScheduler.KEY_ROUTINE_ID);
        String workoutDateIso = getInputData().getString(RoutineReminderScheduler.KEY_WORKOUT_DATE);
        LocalDate targetDate = parseDate(workoutDateIso);

        RoutineDao routineDao = container.database.routineDao();
        RoutineEntity active = routineDao.findActive();
        boolean remindersEnabled = SettingsRepository
                .toSettings(container.database.userSettingDao().findCurrentUser())
                .routineRemindersEnabled();
        if (remindersEnabled && active != null && active.reminderEnabled
                && routineId != null && routineId.equals(active.id)
                && targetDate != null) {
            LocalDate today = Today.of(container.clock, container.zone);
            if (targetDate.equals(today)) {
                try {
                    Routine routine = RoutineMapper.toRoutine(active, routineDao.findSlots(active.id));
                    List<RoutineAdjustment> adjustments = RoutineMapper.toAdjustments(
                            routineDao.findAdjustments(active.id));
                    List<RoutineSession> sessions = RoutineMapper.toSessions(
                            routineDao.findCompletedRoutineSessions());
                    PlannedDay todayPlan = RoutineEngine.dayAt(
                            routine, adjustments, sessions, today, today);
                    if (todayPlan.isWorkoutDay() && todayPlan.status() == PlannedDay.DayStatus.PENDING) {
                        RoutineReminderConfig config = RoutineMapper.toReminderConfig(active);
                        String title = resolveTitle(container, todayPlan,
                                getInputData().getString(RoutineReminderScheduler.KEY_SLOT_LABEL));
                        RoutineReminderNotifications.show(
                                appContext, title, config.reminderTime());
                    }
                } catch (RuntimeException ignored) {
                    // Do not trap WorkManager in a retry/crash loop on a corrupt routine row.
                }
            }
        }

        container.routineReminders.refreshSync();
        return Result.success();
    }

    private String resolveTitle(AppContainer container, PlannedDay todayPlan,
                                @Nullable String fallbackLabel) {
        if (todayPlan.label() != null && !todayPlan.label().trim().isEmpty()) {
            return todayPlan.label().trim();
        }
        if (todayPlan.templateId() != null) {
            WorkoutTemplateEntity template = container.database.templateDao()
                    .findById(todayPlan.templateId());
            if (template != null && template.name != null && !template.name.trim().isEmpty()) {
                return template.name.trim();
            }
        }
        if (fallbackLabel != null && !fallbackLabel.trim().isEmpty()) {
            return fallbackLabel.trim();
        }
        return getApplicationContext().getString(R.string.routine_workout_fallback);
    }

    @Nullable
    private static LocalDate parseDate(@Nullable String isoDate) {
        if (isoDate == null || isoDate.isEmpty()) {
            return null;
        }
        try {
            return LocalDate.parse(isoDate);
        } catch (DateTimeParseException e) {
            return null;
        }
    }
}
