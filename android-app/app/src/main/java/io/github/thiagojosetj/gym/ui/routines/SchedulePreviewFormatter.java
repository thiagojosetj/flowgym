package io.github.thiagojosetj.gym.ui.routines;

import android.content.res.Resources;

import androidx.annotation.Nullable;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.time.format.FormatStyle;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import io.github.thiagojosetj.gym.R;
import io.github.thiagojosetj.gym.domain.routine.PlannedDay;
import io.github.thiagojosetj.gym.domain.routine.SchedulePreview;

/**
 * Formats {@link PlannedDay} slots, weekday labels, and before/after {@link SchedulePreview}
 * diffs for Home and routine dialogs (ROU-01..ROU-03).
 */
public final class SchedulePreviewFormatter {

    private static final int[] WEEKDAY_STRING_IDS = {
            R.string.weekday_mon,
            R.string.weekday_tue,
            R.string.weekday_wed,
            R.string.weekday_thu,
            R.string.weekday_fri,
            R.string.weekday_sat,
            R.string.weekday_sun
    };

    private SchedulePreviewFormatter() {
    }

    public static String weekdayLabel(Resources res, int dayIndex) {
        if (dayIndex >= 0 && dayIndex < WEEKDAY_STRING_IDS.length) {
            return res.getString(WEEKDAY_STRING_IDS[dayIndex]);
        }
        return res.getString(R.string.routine_editor_day_number, dayIndex + 1);
    }

    public static String shortDate(LocalDate date, Locale locale) {
        return DateTimeFormatter.ofLocalizedDate(FormatStyle.SHORT)
                .withLocale(locale)
                .format(date);
    }

    public static String mediumDate(LocalDate date, Locale locale) {
        return DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM)
                .withLocale(locale)
                .format(date);
    }

    public static String workoutName(Resources res, @Nullable String label,
                                     @Nullable String templateId,
                                     Map<String, String> templateNames) {
        if (label != null && !label.trim().isEmpty()) {
            return label.trim();
        }
        if (templateId != null) {
            String name = templateNames.get(templateId);
            if (name != null && !name.trim().isEmpty()) {
                return name.trim();
            }
        }
        return res.getString(R.string.routine_workout_fallback);
    }

    public static String plannedWorkoutName(Resources res, PlannedDay day,
                                            Map<String, String> templateNames) {
        return workoutName(res, day.substituted() ? null : day.label(),
                day.templateId(), templateNames);
    }

    public static String dayLabel(Resources res, PlannedDay day, Map<String, String> templateNames) {
        if (day.kind() == PlannedDay.DayKind.RESCHEDULED_REST) {
            return res.getString(R.string.home_routine_slot_rescheduled);
        }
        if (!day.isWorkoutDay()) {
            return res.getString(R.string.home_routine_slot_rest);
        }
        String base = plannedWorkoutName(res, day, templateNames);
        if (day.substituted()) {
            return res.getString(R.string.home_routine_slot_substituted, base);
        }
        return switch (day.status()) {
            case SKIPPED -> res.getString(R.string.home_routine_slot_skipped, base);
            case COMPLETED -> res.getString(R.string.home_routine_slot_completed, base);
            default -> base;
        };
    }

    public static String previewMessage(Resources res, SchedulePreview preview,
                                        Map<String, String> templateNames, Locale locale,
                                        @Nullable String extraNote) {
        List<String> lines = new ArrayList<>();
        if (extraNote != null && !extraNote.trim().isEmpty()) {
            lines.add(extraNote.trim());
        }
        List<PlannedDay> before = preview.before();
        List<PlannedDay> after = preview.after();
        boolean anyChange = false;
        int count = Math.min(before.size(), after.size());
        for (int i = 0; i < count; i++) {
            PlannedDay b = before.get(i);
            PlannedDay a = after.get(i);
            String day = shortDate(a.date(), locale);
            String beforeLabel = dayLabel(res, b, templateNames);
            String afterLabel = dayLabel(res, a, templateNames);
            if (!b.equals(a) || !beforeLabel.equals(afterLabel)) {
                anyChange = true;
                lines.add(res.getString(R.string.home_routine_preview_day_changed,
                        day, beforeLabel, afterLabel));
            } else {
                lines.add(res.getString(R.string.home_routine_preview_day_same, day, afterLabel));
            }
        }
        if (!anyChange && !preview.hasChanges()) {
            lines.add(res.getString(R.string.home_routine_preview_no_change));
        }
        return String.join("\n", lines);
    }
}
