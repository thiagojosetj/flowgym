package io.github.thiagojosetj.gym.service;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;

import android.Manifest;
import android.app.AlarmManager;
import android.app.Notification;
import android.app.NotificationManager;
import android.os.Build;

import androidx.test.core.app.ApplicationProvider;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.Shadows;
import org.robolectric.annotation.Config;
import org.robolectric.shadows.ShadowAlarmManager;

import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneId;
import java.util.Collections;
import java.util.List;

import io.github.thiagojosetj.gym.R;
import io.github.thiagojosetj.gym.data.repository.RoutineRepository.Choice;
import io.github.thiagojosetj.gym.data.repository.RoutineRepository.Snapshot;
import io.github.thiagojosetj.gym.domain.routine.Routine;
import io.github.thiagojosetj.gym.domain.routine.RoutineAdjustment;
import io.github.thiagojosetj.gym.domain.routine.RoutineKind;
import io.github.thiagojosetj.gym.domain.routine.RoutineReminderConfig;
import io.github.thiagojosetj.gym.domain.routine.RoutineSession;
import io.github.thiagojosetj.gym.domain.routine.RoutineSlot;
import io.github.thiagojosetj.gym.testutil.TestGymApplication;

@RunWith(RobolectricTestRunner.class)
@Config(application = TestGymApplication.class)
public class RoutineReminderSchedulerTest {

    private static final LocalDate MONDAY = LocalDate.of(2026, 9, 21);
    private static final Routine ROUTINE = new Routine("routine", "Ciclo", RoutineKind.CYCLE,
            MONDAY, Collections.singletonList(RoutineSlot.workout(0, "template", "A")));
    private static final RoutineReminderConfig ENABLED =
            new RoutineReminderConfig(true, LocalTime.of(15, 0), 60);

    private static final List<Choice> TEMPLATES =
            Collections.singletonList(new Choice("template", "Nome do treino"));

    private static Snapshot snapshot(RoutineReminderConfig config) {
        return new Snapshot(ROUTINE, Collections.emptyList(), Collections.emptyList(), null,
                config, TEMPLATES);
    }

    @Test
    public void optingOutCancelsTheAlarmAndChangingTheTimeReplacesIt() {
        TestGymApplication app = ApplicationProvider.getApplicationContext();
        RoutineReminderScheduler scheduler = app.routineReminders();
        ShadowAlarmManager alarms = Shadows.shadowOf(app.getSystemService(AlarmManager.class));

        scheduler.reconcile(snapshot(ENABLED), false);
        assertEquals(1, alarms.getScheduledAlarms().size());
        long first = MONDAY.atTime(14, 0).atZone(app.container().currentZone()).toInstant().toEpochMilli();
        assertEquals(first, alarms.getScheduledAlarms().get(0).getTriggerAtMs());

        scheduler.reconcile(snapshot(new RoutineReminderConfig(true, LocalTime.of(17, 0), 60)), false);
        assertEquals(1, alarms.getScheduledAlarms().size());
        assertEquals(first + 2 * 60 * 60 * 1000, alarms.getScheduledAlarms().get(0).getTriggerAtMs());

        scheduler.reconcile(snapshot(new RoutineReminderConfig(false, LocalTime.of(17, 0), 60)), false);
        assertEquals(0, alarms.getScheduledAlarms().size());
    }

    @Test
    public void corruptReminderCancelsStaleAlarmAndFinishesTheBroadcast() {
        TestGymApplication app = ApplicationProvider.getApplicationContext();
        RoutineReminderScheduler scheduler = app.routineReminders();
        ShadowAlarmManager alarms = Shadows.shadowOf(app.getSystemService(AlarmManager.class));
        androidx.sqlite.db.SupportSQLiteDatabase sql =
                app.container().database.getOpenHelper().getWritableDatabase();
        sql.execSQL("INSERT INTO workout_template (id, owner_user_id, name, sort_order, origin, created_at,"
                + " updated_at, sync_status) VALUES ('template', (SELECT meta_value FROM app_metadata"
                + " WHERE meta_key = 'current_user_id'), 'Push', 0, 'CREATED', 0, 0, 'PENDING')");
        app.container().routines.save(ROUTINE, null, ENABLED, () -> {},
                error -> { throw new AssertionError(error); });
        scheduler.refresh();
        assertEquals(1, alarms.getScheduledAlarms().size());

        sql.execSQL("UPDATE routine SET reminder_time = '25:00'");
        int[] finished = {0};
        scheduler.onBroadcast(new android.content.Intent(RoutineReminderScheduler.ACTION_FIRE),
                () -> finished[0]++);
        assertEquals(1, finished[0]);
        assertEquals(0, alarms.getScheduledAlarms().size());

        sql.execSQL("UPDATE routine SET reminder_time = '15:00'");
        scheduler.refresh();
        assertEquals(1, alarms.getScheduledAlarms().size());
        sql.execSQL("UPDATE routine SET reminder_lead_minutes = 721");
        scheduler.refresh();
        assertEquals(0, alarms.getScheduledAlarms().size());
    }

    @Test
    public void invalidationClearsAlarmAndPostedNotificationAndRecoveryReschedules() {
        TestGymApplication app = ApplicationProvider.getApplicationContext();
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            Shadows.shadowOf(app).grantPermissions(Manifest.permission.POST_NOTIFICATIONS);
        }
        RoutineReminderScheduler scheduler = app.routineReminders();
        ShadowAlarmManager alarms = Shadows.shadowOf(app.getSystemService(AlarmManager.class));
        NotificationManager notifications = app.getSystemService(NotificationManager.class);
        androidx.sqlite.db.SupportSQLiteDatabase sql =
                app.container().database.getOpenHelper().getWritableDatabase();
        sql.execSQL("INSERT INTO workout_template (id, owner_user_id, name, sort_order, origin, created_at,"
                + " updated_at, sync_status) VALUES ('template', (SELECT meta_value FROM app_metadata"
                + " WHERE meta_key = 'current_user_id'), 'Push', 0, 'CREATED', 0, 0, 'PENDING')");
        app.container().routines.save(ROUTINE, null, ENABLED, () -> {},
                error -> { throw new AssertionError(error); });
        idleMain();
        assertEquals(1, alarms.getScheduledAlarms().size());
        Instant trigger = MONDAY.atTime(14, 0).atZone(app.container().currentZone()).toInstant();
        app.clock().set(trigger);
        scheduler.deliver(app.container().routines.readSnapshot(),
                new RoutineReminderScheduler.Alarm(MONDAY.toEpochDay(), trigger.toEpochMilli()));
        assertNotNull(Shadows.shadowOf(notifications).getNotification(RoutineReminderScheduler.NOTIFICATION_ID));

        // Room's transaction ends the write and dispatches its invalidation.
        app.container().database.runInTransaction(() ->
                sql.execSQL("UPDATE routine SET reminder_time = '25:00'"));
        idleMain();
        assertEquals(0, alarms.getScheduledAlarms().size());
        assertNull(Shadows.shadowOf(notifications).getNotification(RoutineReminderScheduler.NOTIFICATION_ID));

        app.container().database.runInTransaction(() ->
                sql.execSQL("UPDATE routine SET reminder_time = '17:00'"));
        idleMain();
        assertEquals(1, alarms.getScheduledAlarms().size());
        assertEquals(MONDAY.atTime(16, 0).atZone(app.container().currentZone()).toInstant().toEpochMilli(),
                alarms.getScheduledAlarms().get(0).getTriggerAtMs());

        app.container().database.runInTransaction(() ->
                sql.execSQL("UPDATE routine SET reminder_time = '25:00'"));
        idleMain();
        assertEquals(0, alarms.getScheduledAlarms().size());
        // Simulate recovery without a Room invalidation.
        sql.execSQL("UPDATE routine SET reminder_time = '18:00'");
        idleMain();
        assertEquals(0, alarms.getScheduledAlarms().size());
        Shadows.shadowOf(android.os.Looper.getMainLooper()).idleFor(java.time.Duration.ofMinutes(15));
        assertEquals(1, alarms.getScheduledAlarms().size());
        assertEquals(MONDAY.atTime(17, 0).atZone(app.container().currentZone()).toInstant().toEpochMilli(),
                alarms.getScheduledAlarms().get(0).getTriggerAtMs());
    }

    private static void idleMain() {
        Shadows.shadowOf(android.os.Looper.getMainLooper()).idle();
    }

    @Test
    public void deliveryRequiresTheFreshPlanToRemainPendingAtItsConfiguredTime() {
        ZoneId zone = ZoneId.of("America/Sao_Paulo");
        Instant trigger = MONDAY.atTime(14, 0).atZone(zone).toInstant();
        RoutineReminderScheduler.Alarm alarm = new RoutineReminderScheduler.Alarm(
                MONDAY.toEpochDay(), trigger.toEpochMilli());
        Instant delivered = trigger.plusSeconds(1800);
        assertNotNull(RoutineReminderScheduler.applicable(snapshot(ENABLED), alarm, delivered, zone));
        assertNull(RoutineReminderScheduler.applicable(
                snapshot(new RoutineReminderConfig(false, LocalTime.of(15, 0), 60)), alarm, delivered, zone));
        assertNull(RoutineReminderScheduler.applicable(
                snapshot(new RoutineReminderConfig(true, LocalTime.of(16, 0), 60)), alarm, delivered, zone));
        Snapshot skipped = new Snapshot(ROUTINE,
                Collections.singletonList(RoutineAdjustment.skip("skip", MONDAY, 1)),
                Collections.emptyList(), null, ENABLED, TEMPLATES);
        assertNull(RoutineReminderScheduler.applicable(skipped, alarm, delivered, zone));
        Snapshot completed = new Snapshot(ROUTINE, Collections.emptyList(),
                Collections.singletonList(RoutineSession.forRoutine(
                        "session", MONDAY, "template", ROUTINE.id(), MONDAY)),
                null, ENABLED, TEMPLATES);
        assertNull(RoutineReminderScheduler.applicable(completed, alarm, delivered, zone));
        assertNull(RoutineReminderScheduler.applicable(
                snapshot(ENABLED), alarm, trigger.plusSeconds(24 * 60 * 60), zone));
    }

    @Test
    public void unavailableTemplateCannotAlertEvenWithAStoredRoutineLabel() {
        ZoneId zone = ZoneId.of("America/Sao_Paulo");
        Instant trigger = MONDAY.atTime(14, 0).atZone(zone).toInstant();
        RoutineReminderScheduler.Alarm alarm = new RoutineReminderScheduler.Alarm(
                MONDAY.toEpochDay(), trigger.toEpochMilli());
        // Archived and deleted templates are both absent from the repository's choices.
        Snapshot unavailable = new Snapshot(ROUTINE, Collections.emptyList(),
                Collections.emptyList(), null, ENABLED, Collections.emptyList());
        assertNull(RoutineReminderScheduler.applicable(unavailable, alarm, trigger, zone));
    }

    @Test
    public void notificationHidesTheWorkoutOnTheLockScreenAndIsRemovedOnDeactivation() {
        TestGymApplication app = ApplicationProvider.getApplicationContext();
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            Shadows.shadowOf(app).grantPermissions(Manifest.permission.POST_NOTIFICATIONS);
        }
        RoutineReminderScheduler scheduler = app.routineReminders();
        NotificationManager manager = app.getSystemService(NotificationManager.class);
        Instant trigger = MONDAY.atTime(14, 0).atZone(app.container().currentZone()).toInstant();
        app.clock().set(trigger);
        RoutineReminderScheduler.Alarm alarm = new RoutineReminderScheduler.Alarm(
                MONDAY.toEpochDay(), trigger.toEpochMilli());
        scheduler.deliver(snapshot(ENABLED), alarm);
        Notification notification = Shadows.shadowOf(manager).getNotification(
                RoutineReminderScheduler.NOTIFICATION_ID);
        assertNotNull(notification);
        assertEquals(Notification.VISIBILITY_PRIVATE, notification.visibility);
        assertEquals(app.getString(R.string.routine_reminder_today, "A"),
                notification.extras.getCharSequence(Notification.EXTRA_TITLE).toString());
        assertNotNull(notification.publicVersion);
        assertEquals(app.getString(R.string.routine_reminder_channel),
                notification.publicVersion.extras.getCharSequence(Notification.EXTRA_TITLE).toString());

        scheduler.reconcile(new Snapshot(null, Collections.emptyList(), Collections.emptyList(),
                null, null, TEMPLATES), false);
        assertNull(Shadows.shadowOf(manager).getNotification(RoutineReminderScheduler.NOTIFICATION_ID));
    }
}
