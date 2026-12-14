package io.github.thiagojosetj.gym.domain.export;

import java.util.Locale;

import io.github.thiagojosetj.gym.domain.model.WeightUnit;

/**
 * Shared RFC 4180 cell formatting and spreadsheet formula neutralization helpers for CSV exporters.
 * Compatible with Android API 28+ without core library desugaring.
 */
final class CsvCells {

    private CsvCells() {
    }

    static void appendDisplayWeight(StringBuilder sb, Long grams, WeightUnit unit) {
        if (grams == null) {
            return;
        }
        appendTrimmedDecimal(sb, unit.fromGrams(grams));
    }

    static void appendTrimmedDecimal(StringBuilder sb, Double value) {
        if (value == null || !Double.isFinite(value)) {
            return;
        }
        String formatted = String.format(Locale.ROOT, "%.2f", value);
        if (formatted.indexOf('.') >= 0) {
            int end = formatted.length();
            while (end > 0 && formatted.charAt(end - 1) == '0') {
                end--;
            }
            if (end > 0 && formatted.charAt(end - 1) == '.') {
                end--;
            }
            formatted = formatted.substring(0, end);
        }
        sb.append(formatted);
    }

    static void appendNullableNumber(StringBuilder sb, Number value) {
        if (value != null) {
            sb.append(value);
        }
    }

    static void appendText(StringBuilder sb, String raw) {
        if (raw == null || raw.isEmpty()) {
            return;
        }
        String safe = neutralizeFormula(raw);
        boolean needsQuotes = false;
        for (int i = 0; i < safe.length(); i++) {
            char ch = safe.charAt(i);
            if (ch == ',' || ch == '"' || ch == '\n' || ch == '\r') {
                needsQuotes = true;
                break;
            }
        }
        if (!needsQuotes) {
            sb.append(safe);
            return;
        }
        sb.append('"');
        for (int i = 0; i < safe.length(); i++) {
            char ch = safe.charAt(i);
            if (ch == '"') {
                sb.append("\"\"");
            } else {
                sb.append(ch);
            }
        }
        sb.append('"');
    }

    private static String neutralizeFormula(String value) {
        char first = value.charAt(0);
        if (first == '=' || first == '+' || first == '-' || first == '@'
                || first == '\t' || first == '\r' || first == '\n') {
            return "'" + value;
        }
        int idx = 0;
        while (idx < value.length() && Character.isWhitespace(value.charAt(idx))) {
            idx++;
        }
        if (idx < value.length()) {
            char firstNonSpace = value.charAt(idx);
            if (firstNonSpace == '=' || firstNonSpace == '+'
                    || firstNonSpace == '-' || firstNonSpace == '@') {
                return "'" + value;
            }
        }
        return value;
    }

    static String enumName(Enum<?> value) {
        return value == null ? "" : value.name();
    }
}
