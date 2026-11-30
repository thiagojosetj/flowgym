package io.github.thiagojosetj.gym.data.local.entity;

import androidx.annotation.NonNull;
import androidx.room.ColumnInfo;
import androidx.room.Entity;
import androidx.room.Ignore;
import androidx.room.Index;
import androidx.room.PrimaryKey;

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
}
