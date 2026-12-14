package io.github.thiagojosetj.gym.domain.export;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

import io.github.thiagojosetj.gym.domain.body.BioimpedanceMetric;
import io.github.thiagojosetj.gym.domain.export.UserDataExport.ExportedBodyMeasurement;
import io.github.thiagojosetj.gym.domain.export.UserDataExport.ExportedBodyMetricValue;
import io.github.thiagojosetj.gym.domain.model.WeightUnit;

/**
 * Pure Java RFC 4180 CSV exporter for body measurements and optional bioimpedance metrics (0 deps).
 *
 * <p>Unmeasured fields are emitted as blank cells (never zero — PRODUCT_SPEC §2), mass metrics
 * preserve integer grams alongside the user's configured display unit ({@code kg}/{@code lb}), and
 * text cells neutralize spreadsheet formulas. Compatible with Android API 28+.
 */
public final class BodyMeasurementCsvExporter {

    private static final String HEADER = "measurement_id,local_date,measured_at_epoch_ms,source,"
            + "device_name,body_weight_g,body_weight_display,display_unit,body_fat_pct,"
            + "muscle_mass_g,muscle_mass_display,lean_mass_g,lean_mass_display,fat_mass_g,"
            + "fat_mass_display,water_pct,visceral_fat,notes";

    private BodyMeasurementCsvExporter() {
    }

    public static String toCsv(List<ExportedBodyMeasurement> measurements, WeightUnit displayUnit) {
        WeightUnit unit = displayUnit == null ? WeightUnit.KILOGRAM : displayUnit;
        StringBuilder sb = new StringBuilder(512);
        sb.append(HEADER).append("\r\n");
        if (measurements == null || measurements.isEmpty()) {
            return sb.toString();
        }
        for (ExportedBodyMeasurement measurement : measurements) {
            appendRow(sb, measurement, unit);
        }
        return sb.toString();
    }

    private static void appendRow(
            StringBuilder sb,
            ExportedBodyMeasurement measurement,
            WeightUnit unit) {
        Map<String, Double> values = new HashMap<>();
        for (ExportedBodyMetricValue v : measurement.values()) {
            values.put(v.metricCode(), v.value());
        }

        CsvCells.appendText(sb, measurement.id());
        sb.append(',');
        CsvCells.appendText(sb, measurement.localDate());
        sb.append(',');
        sb.append(measurement.measuredAtMs());
        sb.append(',');
        CsvCells.appendText(sb, measurement.source());
        sb.append(',');
        CsvCells.appendText(sb, measurement.deviceName());
        sb.append(',');

        Long bodyWeightGrams = gramsOrNull(values.get("body_weight"));
        CsvCells.appendNullableNumber(sb, bodyWeightGrams);
        sb.append(',');
        CsvCells.appendDisplayWeight(sb, bodyWeightGrams, unit);
        sb.append(',');
        CsvCells.appendText(sb, unit.symbol());
        sb.append(',');

        CsvCells.appendTrimmedDecimal(sb, values.get(BioimpedanceMetric.BODY_FAT_PERCENT.code()));
        sb.append(',');

        appendMassMetric(sb, values.get(BioimpedanceMetric.MUSCLE_MASS_GRAMS.code()), unit);
        sb.append(',');
        appendMassMetric(sb, values.get(BioimpedanceMetric.LEAN_MASS_GRAMS.code()), unit);
        sb.append(',');
        appendMassMetric(sb, values.get(BioimpedanceMetric.FAT_MASS_GRAMS.code()), unit);
        sb.append(',');

        CsvCells.appendTrimmedDecimal(sb, values.get(BioimpedanceMetric.WATER_PERCENT.code()));
        sb.append(',');
        CsvCells.appendTrimmedDecimal(sb, values.get(BioimpedanceMetric.VISCERAL_FAT.code()));
        sb.append(',');
        CsvCells.appendText(sb, measurement.notes());
        sb.append("\r\n");
    }

    private static void appendMassMetric(StringBuilder sb, Double rawGrams, WeightUnit unit) {
        Long grams = gramsOrNull(rawGrams);
        CsvCells.appendNullableNumber(sb, grams);
        sb.append(',');
        CsvCells.appendDisplayWeight(sb, grams, unit);
    }

    private static Long gramsOrNull(Double raw) {
        return (raw == null || !Double.isFinite(raw)) ? null : Math.round(raw);
    }
}
