package io.github.thiagojosetj.gym.domain.body;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Rules and sanity bounds for body weight measurements (PRODUCT_SPEC PRG-05 / §15).
 *
 * <p>Storage is whole grams (ADR-0008), regardless of whether the user views the screen in kg or
 * lb.
 */
public final class BodyWeightRules {

    /** Minimum plausible human body weight: 20 kg (20,000 g). */
    public static final long MIN_WEIGHT_GRAMS = 20_000L;
    /** Maximum plausible human body weight: 500 kg (500,000 g). */
    public static final long MAX_WEIGHT_GRAMS = 500_000L;
    public static final int MAX_NOTES_LENGTH = 500;

    public static final String METRIC_CODE_BODY_WEIGHT = "body_weight";
    public static final String SOURCE_MANUAL = "MANUAL";

    public enum Error {
        WEIGHT_REQUIRED,
        WEIGHT_OUT_OF_RANGE,
        DATE_REQUIRED,
        NOTES_TOO_LONG
    }

    private BodyWeightRules() {
    }

    public static List<Error> validate(Long weightGrams, LocalDate localDate, String notes) {
        List<Error> errors = new ArrayList<>();
        if (weightGrams == null) {
            errors.add(Error.WEIGHT_REQUIRED);
        } else if (weightGrams < MIN_WEIGHT_GRAMS || weightGrams > MAX_WEIGHT_GRAMS) {
            errors.add(Error.WEIGHT_OUT_OF_RANGE);
        }
        if (localDate == null) {
            errors.add(Error.DATE_REQUIRED);
        }
        String normalized = normalizeNotes(notes);
        if (normalized != null && normalized.length() > MAX_NOTES_LENGTH) {
            errors.add(Error.NOTES_TOO_LONG);
        }
        return Collections.unmodifiableList(errors);
    }

    /** Blank notes become null so an empty field is never stored as an empty string. */
    public static String normalizeNotes(String notes) {
        if (notes == null) {
            return null;
        }
        String trimmed = notes.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }
}
