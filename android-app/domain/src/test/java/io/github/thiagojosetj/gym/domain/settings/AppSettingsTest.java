package io.github.thiagojosetj.gym.domain.settings;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertThrows;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import io.github.thiagojosetj.gym.domain.model.WeightUnit;
import io.github.thiagojosetj.gym.domain.template.TemplateRules;

public class AppSettingsTest {

    @Test
    public void standardDefaultsUseKilogramsSoundVibrationPrefillAndNinetySeconds() {
        AppSettings settings = AppSettings.standard();
        assertEquals(90, settings.defaultRestSeconds());
        assertTrue(settings.restSoundEnabled());
        assertTrue(settings.restVibrationEnabled());
        assertEquals(WeightUnit.KILOGRAM, settings.weightUnit());
        assertTrue(settings.prefillFromPrevious());
        assertTrue(settings.postSetAdvanceFocus());
        assertTrue(settings.routineRemindersEnabled());
    }

    @Test
    public void withWeightUnitAndPrefillPreserveOtherFields() {
        AppSettings updated = AppSettings.standard()
                .withDefaultRestSeconds(120)
                .withRestSoundEnabled(false)
                .withWeightUnit(WeightUnit.POUND)
                .withPrefillFromPrevious(false)
                .withPostSetAdvanceFocus(false)
                .withRoutineRemindersEnabled(false);

        assertEquals(120, updated.defaultRestSeconds());
        assertEquals(false, updated.restSoundEnabled());
        assertTrue(updated.restVibrationEnabled());
        assertEquals(WeightUnit.POUND, updated.weightUnit());
        assertEquals(false, updated.prefillFromPrevious());
        assertEquals(false, updated.postSetAdvanceFocus());
        assertEquals(false, updated.routineRemindersEnabled());
    }

    @Test
    public void rejectsMissingWeightUnitOrOutOfRangeRest() {
        assertThrows(IllegalArgumentException.class, () -> AppSettings.standard().withWeightUnit(null));
        assertThrows(IllegalArgumentException.class, () -> AppSettings.standard().withDefaultRestSeconds(-1));
        assertThrows(IllegalArgumentException.class,
                () -> AppSettings.standard().withDefaultRestSeconds(TemplateRules.MAX_REST_SECONDS + 1));
    }
}
