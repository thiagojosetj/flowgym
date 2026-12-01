package io.github.thiagojosetj.gym.data.local.entity;

import androidx.annotation.NonNull;
import androidx.room.ColumnInfo;
import androidx.room.Entity;
import androidx.room.Ignore;
import androidx.room.Index;
import androidx.room.PrimaryKey;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.UUID;

import io.github.thiagojosetj.gym.domain.body.BioimpedanceMetric;
import io.github.thiagojosetj.gym.domain.body.BodyWeightRules;

/**
 * Catalog of body measurement metrics (PRG-05 in v5; bioimpedance metrics in Phase 11).
 *
 * <p>Body weight uses grams ({@code unit = "g"}) to match ADR-0008 and preserve exact integer
 * precision regardless of the display unit (kg or lb).
 */
@Entity(
        tableName = "body_metric_definition",
        indices = {@Index(value = {"code"}, unique = true)})
public class BodyMetricDefinitionEntity {

    public static final String BODY_WEIGHT_ID = "b8c4f1d2-6e9a-4f3c-9b2d-1a7e5c8d3f01";
    public static final String CODE_BODY_WEIGHT = BodyWeightRules.METRIC_CODE_BODY_WEIGHT;
    public static final String NAME_BODY_WEIGHT = "Peso corporal";
    public static final String UNIT_GRAMS = "g";

    @PrimaryKey
    @NonNull
    public String id = "";

    @NonNull
    public String code = "";

    @NonNull
    public String name = "";

    @NonNull
    public String unit = "";

    @ColumnInfo(name = "sort_order")
    public int sortOrder;

    public BodyMetricDefinitionEntity() {
    }

    @Ignore
    public BodyMetricDefinitionEntity(@NonNull String id, @NonNull String code, @NonNull String name,
                                      @NonNull String unit, int sortOrder) {
        this.id = id;
        this.code = code;
        this.name = name;
        this.unit = unit;
        this.sortOrder = sortOrder;
    }

    public static BodyMetricDefinitionEntity bodyWeight() {
        return new BodyMetricDefinitionEntity(
                BODY_WEIGHT_ID, CODE_BODY_WEIGHT, NAME_BODY_WEIGHT, UNIT_GRAMS, 0);
    }

    public static String idFor(BioimpedanceMetric metric) {
        return UUID.nameUUIDFromBytes(
                ("flowgym:body_metric:" + metric.code()).getBytes(StandardCharsets.UTF_8))
                .toString();
    }

    public static List<BodyMetricDefinitionEntity> allBundled() {
        List<BodyMetricDefinitionEntity> defs = new ArrayList<>(7);
        defs.add(bodyWeight());
        defs.add(new BodyMetricDefinitionEntity(
                idFor(BioimpedanceMetric.BODY_FAT_PERCENT),
                BioimpedanceMetric.BODY_FAT_PERCENT.code(),
                "Gordura corporal",
                BioimpedanceMetric.BODY_FAT_PERCENT.storageUnit(),
                1));
        defs.add(new BodyMetricDefinitionEntity(
                idFor(BioimpedanceMetric.MUSCLE_MASS_GRAMS),
                BioimpedanceMetric.MUSCLE_MASS_GRAMS.code(),
                "Massa muscular",
                BioimpedanceMetric.MUSCLE_MASS_GRAMS.storageUnit(),
                2));
        defs.add(new BodyMetricDefinitionEntity(
                idFor(BioimpedanceMetric.LEAN_MASS_GRAMS),
                BioimpedanceMetric.LEAN_MASS_GRAMS.code(),
                "Massa magra",
                BioimpedanceMetric.LEAN_MASS_GRAMS.storageUnit(),
                3));
        defs.add(new BodyMetricDefinitionEntity(
                idFor(BioimpedanceMetric.FAT_MASS_GRAMS),
                BioimpedanceMetric.FAT_MASS_GRAMS.code(),
                "Massa gorda",
                BioimpedanceMetric.FAT_MASS_GRAMS.storageUnit(),
                4));
        defs.add(new BodyMetricDefinitionEntity(
                idFor(BioimpedanceMetric.WATER_PERCENT),
                BioimpedanceMetric.WATER_PERCENT.code(),
                "Água corporal",
                BioimpedanceMetric.WATER_PERCENT.storageUnit(),
                5));
        defs.add(new BodyMetricDefinitionEntity(
                idFor(BioimpedanceMetric.VISCERAL_FAT),
                BioimpedanceMetric.VISCERAL_FAT.code(),
                "Gordura visceral",
                BioimpedanceMetric.VISCERAL_FAT.storageUnit(),
                6));
        return Collections.unmodifiableList(defs);
    }
}
