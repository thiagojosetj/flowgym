package io.github.thiagojosetj.gym.ui;

import static androidx.test.espresso.Espresso.onView;
import static androidx.test.espresso.Espresso.pressBack;
import static androidx.test.espresso.action.ViewActions.click;
import static androidx.test.espresso.action.ViewActions.replaceText;
import static androidx.test.espresso.action.ViewActions.scrollTo;
import static androidx.test.espresso.assertion.ViewAssertions.matches;
import static androidx.test.espresso.matcher.ViewMatchers.isChecked;
import static androidx.test.espresso.matcher.ViewMatchers.isDisplayed;
import static androidx.test.espresso.matcher.ViewMatchers.isNotChecked;
import static androidx.test.espresso.matcher.ViewMatchers.withContentDescription;
import static androidx.test.espresso.matcher.ViewMatchers.withId;
import static androidx.test.espresso.matcher.ViewMatchers.withText;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import androidx.test.core.app.ActivityScenario;
import androidx.test.core.app.ApplicationProvider;
import androidx.test.ext.junit.runners.AndroidJUnit4;

import com.google.android.material.textfield.TextInputLayout;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.annotation.Config;

import java.util.List;

import io.github.thiagojosetj.gym.AppContainer;
import io.github.thiagojosetj.gym.R;
import io.github.thiagojosetj.gym.data.backup.DatabaseSnapshot;
import io.github.thiagojosetj.gym.data.local.AppDatabase;
import io.github.thiagojosetj.gym.data.local.entity.UserSettingEntity;
import io.github.thiagojosetj.gym.domain.model.WeightUnit;
import io.github.thiagojosetj.gym.testutil.TestContainers;
import io.github.thiagojosetj.gym.testutil.TestGymApplication;

@RunWith(AndroidJUnit4.class)
@Config(application = TestGymApplication.class, qualifiers = "pt-rBR-w411dp-h891dp")
public class SettingsBackupReturnTest {
    private static final long ORIGINAL_TIME = 1234L;

    private static byte[] snapshotWithDifferentSettings() {
        AppDatabase source = TestContainers.inMemoryDatabase();
        try {
            AppContainer original = TestContainers.create(source);
            original.start();
            String owner = original.users.requireCurrentUserId();
            source.userSettingDao().upsert(new UserSettingEntity(owner,
                    UserSettingEntity.KEY_REST_DEFAULT_SECONDS, "120", ORIGINAL_TIME));
            source.userSettingDao().upsert(new UserSettingEntity(owner,
                    UserSettingEntity.KEY_WEIGHT_UNIT, WeightUnit.POUND.name(), ORIGINAL_TIME));
            source.userSettingDao().upsert(new UserSettingEntity(owner,
                    UserSettingEntity.KEY_REST_SOUND, "false", ORIGINAL_TIME));
            source.userSettingDao().upsert(new UserSettingEntity(owner,
                    UserSettingEntity.KEY_REST_VIBRATION, "false", ORIGINAL_TIME));
            source.userSettingDao().upsert(new UserSettingEntity(owner,
                    UserSettingEntity.KEY_PREFILL_FROM_PREVIOUS, "false", ORIGINAL_TIME));
            return new DatabaseSnapshot(source).exportData();
        } finally {
            source.close();
        }
    }

    private static void openBackup() {
        onView(withContentDescription(R.string.action_settings)).perform(click());
        onView(withId(R.id.rest_input)).check(matches(withText("90")));
        onView(withId(R.id.unit_kg)).check(matches(isChecked()));
        onView(withId(R.id.switch_sound)).check(matches(isChecked()));
        onView(withId(R.id.open_backup)).perform(scrollTo(), click());
        onView(withId(R.id.backup_restore)).check(matches(isDisplayed()));
    }

    @Test public void returningFromBackupKeepsRestoredValuesAndOriginalWriteTimes() {
        TestGymApplication app = ApplicationProvider.getApplicationContext();
        AppDatabase destination = app.container().database;
        try (ActivityScenario<MainActivity> ignored = ActivityScenario.launch(MainActivity.class)) {
            openBackup();
            // The old controls are on the navigation back stack when the account changes.
            new DatabaseSnapshot(destination).restore(snapshotWithDifferentSettings());
            pressBack();
            onView(withId(R.id.rest_input)).check(matches(withText("120")));
            onView(withId(R.id.unit_lb)).check(matches(isChecked()));
            onView(withId(R.id.switch_sound)).check(matches(isNotChecked()));
            onView(withId(R.id.switch_vibration)).check(matches(isNotChecked()));
            onView(withId(R.id.switch_prefill_previous)).check(matches(isNotChecked()));
            List<UserSettingEntity> rows = destination.userSettingDao().findCurrentUser();
            assertEquals(5, rows.size());
            for (UserSettingEntity row : rows) assertEquals(row.key, ORIGINAL_TIME, row.updatedAt);

            onView(withId(R.id.rest_input)).perform(scrollTo(), replaceText("135"));
            assertTrue(destination.userSettingDao().findCurrentUser().stream().anyMatch(row ->
                    row.key.equals(UserSettingEntity.KEY_REST_DEFAULT_SECONDS) && row.value.equals("135")));
        }
    }

    @Test public void restoringWhileARestFieldHadFocusDoesNotReviveTheOldValidationError() {
        TestGymApplication app = ApplicationProvider.getApplicationContext();
        AppDatabase destination = app.container().database;
        try (ActivityScenario<MainActivity> scenario = ActivityScenario.launch(MainActivity.class)) {
            onView(withContentDescription(R.string.action_settings)).perform(click());
            onView(withId(R.id.rest_input)).perform(scrollTo(), click(), replaceText("9999"));
            scenario.recreate();
            onView(withId(R.id.rest_input)).check(matches(withText("9999")));
            onView(withId(R.id.open_backup)).perform(scrollTo(), click());
            new DatabaseSnapshot(destination).restore(snapshotWithDifferentSettings());
            pressBack();
            onView(withId(R.id.rest_input)).check(matches(withText("120")));
            scenario.onActivity(activity -> {
                TextInputLayout layout = activity.findViewById(R.id.rest_layout);
                assertNull(layout.getError());
            });
            scenario.recreate();
            onView(withId(R.id.rest_input)).check(matches(withText("120")));
            for (UserSettingEntity row : destination.userSettingDao().findCurrentUser()) {
                assertEquals(row.key, ORIGINAL_TIME, row.updatedAt);
            }
        }
    }

    @Test public void focusedTextSurvivesAnUnrelatedDatabaseEmissionAndRecreationWithoutWriting() {
        TestGymApplication app = ApplicationProvider.getApplicationContext();
        AppContainer container = app.container();
        AppDatabase db = container.database;
        try (ActivityScenario<MainActivity> scenario = ActivityScenario.launch(MainActivity.class)) {
            onView(withContentDescription(R.string.action_settings)).perform(click());
            onView(withId(R.id.rest_input)).perform(scrollTo(), click(), replaceText("9999"));
            scenario.onActivity(activity -> {
                assertTrue(activity.findViewById(R.id.rest_input).hasFocus());
                db.userSettingDao().upsert(new UserSettingEntity(container.users.requireCurrentUserId(),
                        UserSettingEntity.KEY_REST_SOUND, "false", ORIGINAL_TIME));
            });
            onView(withId(R.id.switch_sound)).check(matches(isNotChecked()));
            onView(withId(R.id.rest_input)).check(matches(withText("9999")));
            scenario.recreate();
            onView(withId(R.id.rest_input)).check(matches(withText("9999")));
            assertEquals(1, db.userSettingDao().findCurrentUser().size());
        }
    }

    @Test public void returningWithoutRestoringKeepsTheInstallationEligibleForRestore() {
        TestGymApplication app = ApplicationProvider.getApplicationContext();
        try (ActivityScenario<MainActivity> ignored = ActivityScenario.launch(MainActivity.class)) {
            openBackup();
            pressBack();
            onView(withId(R.id.rest_input)).check(matches(withText("90")));
            assertTrue(app.container().database.userSettingDao().findCurrentUser().isEmpty());
        }
    }
}
