package io.github.thiagojosetj.gym.ui.settings;

import android.content.Context;
import android.content.res.Resources;

import androidx.test.core.app.ApplicationProvider;
import androidx.test.ext.junit.runners.AndroidJUnit4;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.annotation.Config;

import io.github.thiagojosetj.gym.domain.export.BackupImportReport;
import io.github.thiagojosetj.gym.testutil.TestGymApplication;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

@RunWith(AndroidJUnit4.class)
@Config(application = TestGymApplication.class, qualifiers = "pt-rBR-w411dp-h891dp")
public class SettingsImportFeedbackTest {

    @Test
    public void formatsHonestImportFeedbackIncludingUnresolvedCounts() {
        Context context = ApplicationProvider.getApplicationContext();
        Resources res = context.getResources();

        String cleanSuccess = SettingsFragment.formatImportFeedback(
                res, new BackupImportReport(2, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0));
        assertTrue(cleanSuccess.contains("2 registros restaurados"));
        assertFalse(cleanSuccess.contains("ignorado"));

        String oneSkipped = SettingsFragment.formatImportFeedback(
                res, new BackupImportReport(2, 0, 0, 0, 0, 0, 0, 0, 0, 0, 1));
        assertTrue(oneSkipped.contains("2 registros restaurados"));
        assertTrue(oneSkipped.contains("1 item ignorado por referência incompatível"));

        String manySkipped = SettingsFragment.formatImportFeedback(
                res, new BackupImportReport(1, 0, 0, 0, 0, 0, 0, 0, 0, 0, 3));
        assertTrue(manySkipped.contains("1 registro restaurado"));
        assertTrue(manySkipped.contains("3 itens ignorados por referência incompatível"));

        String onlyUnresolved = SettingsFragment.formatImportFeedback(
                res, new BackupImportReport(0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 2));
        assertTrue(onlyUnresolved.contains("2 itens ignorados"));
        assertFalse(onlyUnresolved.contains("não contém registros"));

        String existingAndUnresolved = SettingsFragment.formatImportFeedback(
                res, new BackupImportReport(0, 0, 0, 0, 0, 0, 0, 0, 0, 4, 2));
        assertTrue(existingAndUnresolved.contains("4"));
        assertTrue(existingAndUnresolved.contains("2 itens ignorados"));

        String empty = SettingsFragment.formatImportFeedback(
                res, new BackupImportReport(0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0));
        assertTrue(empty.contains("não contém registros"));
    }
}
