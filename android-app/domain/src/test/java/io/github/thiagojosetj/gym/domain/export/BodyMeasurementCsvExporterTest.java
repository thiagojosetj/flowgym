package io.github.thiagojosetj.gym.domain.export;

import org.junit.Test;

import java.time.LocalDate;
import java.util.Arrays;
import java.util.Collections;

import io.github.thiagojosetj.gym.domain.body.BioimpedanceMetric;
import io.github.thiagojosetj.gym.domain.export.UserDataExport.ExportedBodyMeasurement;
import io.github.thiagojosetj.gym.domain.export.UserDataExport.ExportedBodyMetricValue;
import io.github.thiagojosetj.gym.domain.model.WeightUnit;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class BodyMeasurementCsvExporterTest {

    @Test
    public void keepsAbsentBioimpedanceMetricsBlankNeverZeroAndConvertsMassToConfiguredUnit() {
        ExportedBodyMeasurement partial = new ExportedBodyMeasurement(
                "bm-1",
                "2026-09-21",
                5000L,
                "MANUAL",
                "=SUM(A1)",
                "-malicious note, \"quoted\"",
                Arrays.asList(
                        new ExportedBodyMetricValue("body_weight", "Peso corporal", "g", 80_000.0),
                        new ExportedBodyMetricValue(
                                BioimpedanceMetric.BODY_FAT_PERCENT.code(), "Gordura", "%", 14.5)));

        String csvLb = BodyMeasurementCsvExporter.toCsv(
                Collections.singletonList(partial), WeightUnit.POUND);

        String[] lines = csvLb.split("\r\n");
        assertEquals(2, lines.length);
        assertEquals(
                "measurement_id,local_date,measured_at_epoch_ms,source,device_name,body_weight_g,"
                        + "body_weight_display,display_unit,body_fat_pct,muscle_mass_g,"
                        + "muscle_mass_display,lean_mass_g,lean_mass_display,fat_mass_g,"
                        + "fat_mass_display,water_pct,visceral_fat,notes",
                lines[0]);
        assertEquals(
                "bm-1,2026-09-21,5000,MANUAL,'=SUM(A1),80000,176.37,lb,14.5,,,,,,,,,"
                        + "\"'-malicious note, \"\"quoted\"\"\"",
                lines[1]);
        assertFalse(lines[1].contains(",0,"));
    }

    @Test
    public void exportsAllBioimpedanceColumnsWhenPresentAndReturnsHeaderOnlyWhenEmpty() {
        String emptyCsv = BodyMeasurementCsvExporter.toCsv(Collections.emptyList(), WeightUnit.KILOGRAM);
        assertEquals(1, emptyCsv.split("\r\n").length);

        ExportedBodyMeasurement full = new ExportedBodyMeasurement(
                "bm-2",
                "2026-09-21",
                6000L,
                "MANUAL",
                "Tanita",
                "Jejum",
                Arrays.asList(
                        new ExportedBodyMetricValue("body_weight", "Peso", "g", 80_000.0),
                        new ExportedBodyMetricValue(BioimpedanceMetric.BODY_FAT_PERCENT.code(), "BF", "%", 15.0),
                        new ExportedBodyMetricValue(BioimpedanceMetric.MUSCLE_MASS_GRAMS.code(), "Musc", "g", 38_000.0),
                        new ExportedBodyMetricValue(BioimpedanceMetric.LEAN_MASS_GRAMS.code(), "Magra", "g", 68_000.0),
                        new ExportedBodyMetricValue(BioimpedanceMetric.FAT_MASS_GRAMS.code(), "Gorda", "g", 12_000.0),
                        new ExportedBodyMetricValue(BioimpedanceMetric.WATER_PERCENT.code(), "Água", "%", 60.2),
                        new ExportedBodyMetricValue(BioimpedanceMetric.VISCERAL_FAT.code(), "Visceral", "nível", 6.0)));

        String csvKg = BodyMeasurementCsvExporter.toCsv(
                Collections.singletonList(full), WeightUnit.KILOGRAM);
        assertTrue(csvKg.contains("bm-2,2026-09-21,6000,MANUAL,Tanita,80000,80,kg,15,38000,38,68000,68,12000,12,60.2,6,Jejum"));
        assertEquals("flowgym-medidas-2026-09-21.csv",
                ExportFilename.csvBodyMeasurements(LocalDate.of(2026, 9, 21)));
    }

    @Test
    public void omitsNonFiniteValuesInsteadOfWritingZeroOrNaNAndNeutralizesWhitespacePrefixedFormulas() {
        ExportedBodyMeasurement weird = new ExportedBodyMeasurement(
                "bm-weird",
                "2026-09-21",
                7000L,
                "MANUAL",
                "  =CMD|calc",
                "\n=HYPERLINK(\"x\")",
                Arrays.asList(
                        new ExportedBodyMetricValue("body_weight", "Peso", "g", Double.NaN),
                        new ExportedBodyMetricValue(
                                BioimpedanceMetric.BODY_FAT_PERCENT.code(), "BF", "%", Double.POSITIVE_INFINITY),
                        new ExportedBodyMetricValue(
                                BioimpedanceMetric.MUSCLE_MASS_GRAMS.code(), "Musc", "g", Double.NEGATIVE_INFINITY),
                        new ExportedBodyMetricValue(
                                BioimpedanceMetric.WATER_PERCENT.code(), "Water", "%", Double.NaN)));

        String csv = BodyMeasurementCsvExporter.toCsv(
                Collections.singletonList(weird), WeightUnit.KILOGRAM);

        String[] lines = csv.split("\r\n");
        assertEquals(2, lines.length);
        assertFalse(csv.contains("NaN"));
        assertFalse(csv.contains("Infinity"));
        assertFalse(lines[1].contains(",0,"));
        assertTrue(lines[1].contains(",MANUAL,'  =CMD|calc,,,kg,,,,,,,,,,\"'\n=HYPERLINK(\"\"x\"\")\""));
    }
}
