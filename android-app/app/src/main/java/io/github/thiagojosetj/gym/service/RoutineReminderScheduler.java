package io.github.thiagojosetj.gym.service;

import androidx.annotation.Nullable;
import androidx.annotation.WorkerThread;
import androidx.work.Data;
import androidx.work.ExistingWorkPolicy;
import androidx.work.OneTimeWorkRequest;
import androidx.work.WorkManager;

import android.content.Context;
import android.util.Log;

import java.time.Clock;
import java.time.Duration;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeParseException;
import java.util.List;
import java.util.concurrent.TimeUnit;
import java.util.function.Supplier;

import io.github.thiagojosetj.gym.core.AppExecutors;
import io.github.thiagojosetj.gym.data.local.AppDatabase;
import io.github.thiagojosetj.gym.data.local.dao.RoutineDao;
import io.github.thiagojosetj.gym.data.local.dao.UserSettingDao;
import io.github.thiagojosetj.gym.data.local.entity.RoutineEntity;
import io.github.thiagojosetj.gym.data.repository.RoutineMapper;
import io.github.thiagojosetj.gym.data.repository.SettingsRepository;
import io.github.thiagojosetj.gym.domain.routine.Routine;
import io.github.thiagojosetj.gym.domain.routine.RoutineAdjustment;
import io.github.thiagojosetj.gym.domain.routine.RoutineReminderConfig;
import io.github.thiagojosetj.gym.domain.routine.RoutineReminderPolicy;
import io.github.thiagojosetj.gym.domain.routine.RoutineSession;

/**
 * Coordinates WorkManager unique reminders from {@link RoutineReminderPolicy} whenever the active
 * routine, schedule adjustments, or completed sessions change (ROU-04, ADR-0044).
 */
public final class RoutineReminderScheduler {

    private static final String TAG = "RoutineReminderSched";
    public static final String UNIQUE_WORK_NAME = "routine_workout_reminder";
    public static final String KEY_ROUTINE_ID = "routine_id";
    public static final String KEY_WORKOUT_DATE = "workout_date";
    public static final String KEY_TEMPLATE_ID = "template_id";
    public static final String KEY_SLOT_LABEL = "slot_label";

    public interface WorkGateway {
        void schedule(long delayMillis, String routineId, String workoutDateIso,
                      String templateId, @Nullable String label);

        void cancel();
    }

    private final RoutineDao routineDao;
    private final UserSettingDao settingDao;
    private final Clock clock;
    private final Supplier<ZoneId> zone;
    private final AppExecutors executors;
    private final WorkGateway gateway;

    public RoutineReminderScheduler(AppDatabase database, Clock clock, Supplier<ZoneId> zone,
                                    AppExecutors executors, WorkGateway gateway) {
        this.routineDao = database.routineDao();
        this.settingDao = database.userSettingDao();
        this.clock = clock;
        this.zone = zone;
        this.executors = executors;
        this.gateway = gateway;
    }

    public static WorkGateway workManagerGateway(Context context) {
        Context appContext = context.getApplicationContext();
        return new WorkGateway() {
            @Override
            public void schedule(long delayMillis, String routineId, String workoutDateIso,
                                 String templateId, @Nullable String label) {
                Data input = new Data.Builder()
                        .putString(KEY_ROUTINE_ID, routineId)
                        .putString(KEY_WORKOUT_DATE, workoutDateIso)
                        .putString(KEY_TEMPLATE_ID, templateId)
                        .putString(KEY_SLOT_LABEL, label)
                        .build();
                OneTimeWorkRequest request = new OneTimeWorkRequest.Builder(
                        RoutineReminderWorker.class)
                        .setInitialDelay(Math.max(0L, delayMillis), TimeUnit.MILLISECONDS)
                        .setInputData(input)
                        .build();
                try {
                    WorkManager.getInstance(appContext).enqueueUniqueWork(
                            UNIQUE_WORK_NAME, ExistingWorkPolicy.REPLACE, request);
                } catch (IllegalStateException e) {
                    // Robolectric tests using the manifest Application do not initialize WorkManager.
                    Log.w(TAG, "WorkManager unavailable when scheduling reminder", e);
                }
            }

            @Override
            public void cancel() {
                try {
                    WorkManager.getInstance(appContext).cancelUniqueWork(UNIQUE_WORK_NAME);
                } catch (IllegalStateException e) {
                    Log.w(TAG, "WorkManager unavailable when cancelling reminder", e);
                }
            }
        };
    }

    public static WorkGateway noOpGateway() {
        return new WorkGateway() {
            @Override
            public void schedule(long delayMillis, String routineId, String workoutDateIso,
                                 String templateId, @Nullable String label) {
                // Intentionally a no-op for unit/UI tests outside WorkManager.
            }

            @Override
            public void cancel() {
                // Intentionally a no-op for unit/UI tests outside WorkManager.
            }
        };
    }

    public void refreshAsync() {
        executors.diskIO().execute(this::refreshSync);
    }

    @WorkerThread
    public void refreshSync() {
        if (!SettingsRepository.toSettings(settingDao.findCurrentUser()).routineRemindersEnabled()) {
            gateway.cancel();
            return;
        }
        RoutineEntity active = routineDao.findActive();
        if (active == null || !active.reminderEnabled) {
            gateway.cancel();
            return;
        }
        RoutineReminderConfig config = RoutineMapper.toReminderConfig(active);
        Routine routine;
        RoutineReminderPolicy.NextReminder next;
        LocalDateTime now = clock.instant().atZone(zone.get()).toLocalDateTime();
        try {
            routine = RoutineMapper.toRoutine(active, routineDao.findSlots(active.id));
            List<RoutineAdjustment> adjustments = RoutineMapper.toAdjustments(
                    routineDao.findAdjustments(active.id));
            List<RoutineSession> sessions = RoutineMapper.toSessions(
                    routineDao.findCompletedRoutineSessions());
            next = RoutineReminderPolicy.nextReminder(
                    routine, adjustments, sessions, config, now);
        } catch (IllegalArgumentException | DateTimeParseException ignored) {
            gateway.cancel();
            return;
        }
        if (next == null) {
            gateway.cancel();
            return;
        }
        long delayMillis = Math.max(0L, Duration.between(now, next.triggerAt()).toMillis());
        gateway.schedule(delayMillis, routine.id(), next.workoutDate().toString(),
                next.templateId(), next.label());
    }
}
