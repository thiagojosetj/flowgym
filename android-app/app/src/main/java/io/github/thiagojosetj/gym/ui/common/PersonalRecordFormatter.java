package io.github.thiagojosetj.gym.ui.common;

import android.content.res.Resources;

import java.util.Locale;

import io.github.thiagojosetj.gym.R;
import io.github.thiagojosetj.gym.domain.model.WeightUnit;
import io.github.thiagojosetj.gym.domain.progress.PersonalRecordEntry;

/**
 * Formats {@link PersonalRecordEntry} values in the account's active {@link WeightUnit} while
 * preserving the snapshot load basis ({@code /halter} vs total) on load-based records
 * (PRODUCT_SPEC §6.4 and §10).
 */
public final class PersonalRecordFormatter {

    private PersonalRecordFormatter() {
    }

    public static String typeLabel(Resources res, PersonalRecordEntry entry, WeightUnit unit,
                                   Locale locale) {
        return switch (entry.recordType()) {
            case MAX_WEIGHT -> res.getString(R.string.exercise_progress_record_max_load);
            case MAX_SET_VOLUME -> res.getString(R.string.exercise_progress_record_set_volume);
            case MAX_SESSION_VOLUME ->
                    res.getString(R.string.exercise_progress_record_session_volume);
            case MAX_REPS_AT_WEIGHT -> {
                String load = entry.weightGrams() == null
                        ? res.getString(R.string.history_set_no_value)
                        : loadText(res, entry.weightGrams(), entry.isLoadPerImplement(), unit,
                                locale);
                yield res.getString(R.string.pr_type_max_reps_at_weight, load);
            }
            case EST_1RM -> res.getString(R.string.pr_type_est_1rm);
        };
    }

    public static String valueText(Resources res, PersonalRecordEntry entry, WeightUnit unit,
                                   Locale locale) {
        return switch (entry.recordType()) {
            case MAX_REPS_AT_WEIGHT -> {
                int reps = (int) entry.value();
                yield res.getQuantityString(R.plurals.exercise_progress_reps, reps, reps);
            }
            case MAX_WEIGHT, MAX_SET_VOLUME, MAX_SESSION_VOLUME, EST_1RM ->
                    loadText(res, entry.value(), entry.isLoadPerImplement(), unit, locale);
        };
    }

    public static String loadText(Resources res, long grams, boolean perImplement, WeightUnit unit,
                                  Locale locale) {
        String value = NumberInput.formatDecimal(unit.fromGrams(grams), locale);
        return res.getString(perImplement
                        ? R.string.session_weight_per_implement_value
                        : R.string.session_weight_value,
                value, unit.symbol());
    }
}
