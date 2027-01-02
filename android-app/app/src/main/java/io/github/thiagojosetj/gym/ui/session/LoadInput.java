package io.github.thiagojosetj.gym.ui.session;

import androidx.annotation.Nullable;

import io.github.thiagojosetj.gym.ui.common.NumberInput;

/** The workout keyboard and the sign shortcut use the same validation as confirmation. */
final class LoadInput {
    private LoadInput() {}

    /** Keep assistance signed. A sign on its own is unfinished input, never an erasure. */
    @Nullable
    static Double parse(String raw, boolean bodyWeight) {
        String text = raw.trim();
        boolean negative = text.startsWith("-") || text.startsWith("−");
        if (!negative && !text.startsWith("+")) {
            return NumberInput.parseDecimal(trimSeparator(text));
        }
        if (!bodyWeight) throw new NumberFormatException("Signed load outside body-weight exercise");
        Double magnitude = NumberInput.parseDecimal(trimSeparator(text.substring(1)));
        if (magnitude == null) throw new NumberFormatException("Missing load");
        return negative ? -magnitude : magnitude;
    }

    /**
     * "42," is a valid moment of typing (SetDraft says so), and the user can tap the check without
     * leaving the field, because a button does not take focus in touch mode. Dropping the dangling
     * separator confirms the set instead of failing with a generic error.
     */
    private static String trimSeparator(String text) {
        String trimmed = text == null ? "" : text.trim();
        if (trimmed.matches("\\d{1,6}[,.]")) {
            return trimmed.substring(0, trimmed.length() - 1);
        }
        return trimmed;
    }

    /** Preserve the original decimal separator and precision, including a trailing comma. */
    @Nullable
    static String flipped(String raw) {
        String text = raw.trim();
        try {
            Double value = parse(text, true);
            if (value == null || value == 0) return null;
        } catch (NumberFormatException invalid) {
            return null;
        }
        if (text.startsWith("-") || text.startsWith("−")) return text.substring(1);
        return "-" + (text.startsWith("+") ? text.substring(1) : text);
    }
}
