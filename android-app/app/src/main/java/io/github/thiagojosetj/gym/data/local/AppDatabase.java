package io.github.thiagojosetj.gym.data.local;

import android.content.Context;

import androidx.annotation.NonNull;
import androidx.room.Database;
import androidx.room.Room;
import androidx.room.RoomDatabase;
import androidx.room.migration.Migration;
import androidx.sqlite.db.SupportSQLiteDatabase;

import io.github.thiagojosetj.gym.data.local.dao.AchievementDao;
import io.github.thiagojosetj.gym.data.local.dao.BodyMeasurementDao;
import io.github.thiagojosetj.gym.data.local.dao.CatalogDao;
import io.github.thiagojosetj.gym.data.local.dao.ExerciseDao;
import io.github.thiagojosetj.gym.data.local.dao.GoalDao;
import io.github.thiagojosetj.gym.data.local.dao.MetadataDao;
import io.github.thiagojosetj.gym.data.local.dao.PersonalRecordDao;
import io.github.thiagojosetj.gym.data.local.dao.RoutineDao;
import io.github.thiagojosetj.gym.data.local.dao.SessionDao;
import io.github.thiagojosetj.gym.data.local.dao.SyncDao;
import io.github.thiagojosetj.gym.data.local.dao.TechniqueDao;
import io.github.thiagojosetj.gym.data.local.dao.TemplateDao;
import io.github.thiagojosetj.gym.data.local.dao.UserSettingDao;
import io.github.thiagojosetj.gym.data.local.dao.UserProfileDao;
import io.github.thiagojosetj.gym.data.local.entity.AchievementDefinitionEntity;
import io.github.thiagojosetj.gym.data.local.entity.AchievementTierEntity;
import io.github.thiagojosetj.gym.data.local.entity.AppMetadataEntity;
import io.github.thiagojosetj.gym.data.local.entity.BodyMeasurementEntity;
import io.github.thiagojosetj.gym.data.local.entity.BodyMetricDefinitionEntity;
import io.github.thiagojosetj.gym.data.local.entity.BodyMetricValueEntity;
import io.github.thiagojosetj.gym.data.local.entity.EquipmentEntity;
import io.github.thiagojosetj.gym.data.local.entity.ExerciseEntity;
import io.github.thiagojosetj.gym.data.local.entity.ExerciseEquipmentEntity;
import io.github.thiagojosetj.gym.data.local.entity.ExerciseMuscleEntity;
import io.github.thiagojosetj.gym.data.local.entity.GoalEntity;
import io.github.thiagojosetj.gym.data.local.entity.MuscleEntity;
import io.github.thiagojosetj.gym.data.local.entity.PersonalRecordEntity;
import io.github.thiagojosetj.gym.data.local.entity.RoutineAdjustmentEntity;
import io.github.thiagojosetj.gym.data.local.entity.RoutineEntity;
import io.github.thiagojosetj.gym.data.local.entity.RoutineSlotEntity;
import io.github.thiagojosetj.gym.data.local.entity.SessionExerciseEntity;
import io.github.thiagojosetj.gym.data.local.entity.SessionExerciseGroupEntity;
import io.github.thiagojosetj.gym.data.local.entity.SessionPauseEntity;
import io.github.thiagojosetj.gym.data.local.entity.SetLogEntity;
import io.github.thiagojosetj.gym.data.local.entity.SyncConflictEntity;
import io.github.thiagojosetj.gym.data.local.entity.SyncStateEntity;
import io.github.thiagojosetj.gym.data.local.entity.TemplateExerciseEntity;
import io.github.thiagojosetj.gym.data.local.entity.TemplateExerciseGroupEntity;
import io.github.thiagojosetj.gym.data.local.entity.TemplateSetEntity;
import io.github.thiagojosetj.gym.data.local.entity.TrainingTechniqueEntity;
import io.github.thiagojosetj.gym.data.local.entity.UserAchievementEntity;
import io.github.thiagojosetj.gym.data.local.entity.UserProfileEntity;
import io.github.thiagojosetj.gym.data.local.entity.UserSettingEntity;
import io.github.thiagojosetj.gym.data.local.entity.WorkoutSessionEntity;
import io.github.thiagojosetj.gym.data.local.entity.WorkoutTemplateEntity;

/**
 * The local database: the app's source of truth (offline-first). Schema docs: docs/DATABASE.md.
 *
 * <p>Every schema change needs a new version, an explicit Migration and a MigrationTestHelper
 * test. Destructive migrations are never used: people log real training history here.
 */
@Database(
        version = AppDatabase.VERSION,
        exportSchema = true,
        entities = {
                AppMetadataEntity.class,
                UserProfileEntity.class,
                MuscleEntity.class,
                EquipmentEntity.class,
                ExerciseEntity.class,
                ExerciseMuscleEntity.class,
                ExerciseEquipmentEntity.class,
                WorkoutTemplateEntity.class,
                TemplateExerciseEntity.class,
                TemplateExerciseGroupEntity.class,
                TemplateSetEntity.class,
                TrainingTechniqueEntity.class,
                UserSettingEntity.class,
                WorkoutSessionEntity.class,
                SessionPauseEntity.class,
                SessionExerciseEntity.class,
                SessionExerciseGroupEntity.class,
                SetLogEntity.class,
                BodyMetricDefinitionEntity.class,
                BodyMeasurementEntity.class,
                BodyMetricValueEntity.class,
                PersonalRecordEntity.class,
                RoutineEntity.class,
                RoutineSlotEntity.class,
                RoutineAdjustmentEntity.class,
                GoalEntity.class,
                AchievementDefinitionEntity.class,
                AchievementTierEntity.class,
                UserAchievementEntity.class,
                SyncStateEntity.class,
                SyncConflictEntity.class
        })
public abstract class AppDatabase extends RoomDatabase {

    /** Current schema version. Bump together with a Migration and a migration test. */
    public static final int VERSION = 9;

    public static final String FILE_NAME = "gym.db";

    public abstract MetadataDao metadataDao();

    public abstract UserProfileDao userProfileDao();

    public abstract CatalogDao catalogDao();

    public abstract ExerciseDao exerciseDao();

    public abstract TemplateDao templateDao();

    public abstract TechniqueDao techniqueDao();

    public abstract SessionDao sessionDao();

    public abstract UserSettingDao userSettingDao();

    public abstract BodyMeasurementDao bodyMeasurementDao();

    public abstract PersonalRecordDao personalRecordDao();

    public abstract RoutineDao routineDao();

    public abstract GoalDao goalDao();

    public abstract AchievementDao achievementDao();

    public abstract SyncDao syncDao();

    /**
     * v1 → v2: training techniques (data-driven, PRODUCT_SPEC §6.2), account-level settings, and the
     * technique of each planned set.
     *
     * <p>The statements are copied from the generated schema (app/schemas/.../2.json) so the result
     * matches what Room expects byte for byte; {@code MigrationTest} proves it.
     */
    public static final Migration MIGRATION_1_2 = new Migration(1, 2) {
        @Override
        public void migrate(@NonNull SupportSQLiteDatabase db) {
            db.execSQL("CREATE TABLE IF NOT EXISTS `training_technique` (`id` TEXT NOT NULL,"
                    + " `owner_user_id` TEXT, `code` TEXT NOT NULL, `name` TEXT NOT NULL, `scope` TEXT NOT NULL,"
                    + " `counts_as_working_set` INTEGER NOT NULL, `description` TEXT, `instructions` TEXT,"
                    + " `params_schema` TEXT, `sort_order` INTEGER NOT NULL, `is_active` INTEGER NOT NULL,"
                    + " `created_at` INTEGER NOT NULL, `updated_at` INTEGER NOT NULL, PRIMARY KEY(`id`))");
            db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_training_technique_code`"
                    + " ON `training_technique` (`code`)");
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_training_technique_owner_user_id`"
                    + " ON `training_technique` (`owner_user_id`)");

            db.execSQL("CREATE TABLE IF NOT EXISTS `user_setting` (`owner_user_id` TEXT NOT NULL,"
                    + " `setting_key` TEXT NOT NULL, `value` TEXT NOT NULL, `updated_at` INTEGER NOT NULL,"
                    + " `sync_status` TEXT NOT NULL, PRIMARY KEY(`owner_user_id`, `setting_key`))");

            // A nullable column added with a REFERENCES clause defaults to NULL, which is what
            // SQLite requires while foreign keys are enforced.
            db.execSQL("ALTER TABLE `template_set` ADD COLUMN `technique_id` TEXT"
                    + " REFERENCES `training_technique`(`id`) ON UPDATE NO ACTION ON DELETE NO ACTION");
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_template_set_technique_id`"
                    + " ON `template_set` (`technique_id`)");
        }
    };

    /**
     * v2 -> v3: the session tables (PRODUCT_SPEC section 4.3), so a workout can be performed and
     * kept as history. Statements copied from the generated schema (app/schemas/.../3.json).
     *
     * <p>Only new tables: nothing existing is touched, so an interrupted upgrade cannot damage the
     * templates the user already has.
     */
    public static final Migration MIGRATION_2_3 = new Migration(2, 3) {
        @Override
        public void migrate(@NonNull SupportSQLiteDatabase db) {
            db.execSQL("CREATE TABLE IF NOT EXISTS `workout_session` (`id` TEXT NOT NULL,"
                    + " `owner_user_id` TEXT NOT NULL, `template_id` TEXT, `name` TEXT NOT NULL, `notes` TEXT,"
                    + " `status` TEXT NOT NULL, `started_at` INTEGER NOT NULL, `ended_at` INTEGER,"
                    + " `time_zone` TEXT NOT NULL, `local_date` TEXT NOT NULL, `total_paused_ms` INTEGER NOT NULL,"
                    + " `rating` INTEGER, `rest_set_log_id` TEXT, `rest_ends_at` INTEGER,"
                    + " `rest_remaining_ms_when_paused` INTEGER, `created_at` INTEGER NOT NULL,"
                    + " `updated_at` INTEGER NOT NULL, `deleted_at` INTEGER, `sync_status` TEXT NOT NULL,"
                    + " `server_version` INTEGER, PRIMARY KEY(`id`))");
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_workout_session_owner_user_id`"
                    + " ON `workout_session` (`owner_user_id`)");
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_workout_session_owner_user_id_local_date`"
                    + " ON `workout_session` (`owner_user_id`, `local_date`)");

            db.execSQL("CREATE TABLE IF NOT EXISTS `session_pause` (`id` TEXT NOT NULL,"
                    + " `session_id` TEXT NOT NULL, `started_at` INTEGER NOT NULL, `ended_at` INTEGER,"
                    + " PRIMARY KEY(`id`), FOREIGN KEY(`session_id`) REFERENCES `workout_session`(`id`)"
                    + " ON UPDATE NO ACTION ON DELETE CASCADE )");
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_session_pause_session_id`"
                    + " ON `session_pause` (`session_id`)");

            db.execSQL("CREATE TABLE IF NOT EXISTS `session_exercise` (`id` TEXT NOT NULL,"
                    + " `session_id` TEXT NOT NULL, `exercise_id` TEXT NOT NULL, `template_exercise_id` TEXT,"
                    + " `position` INTEGER NOT NULL, `exercise_name` TEXT NOT NULL, `tracking_type` TEXT NOT NULL,"
                    + " `load_basis` TEXT NOT NULL, `implement_count` INTEGER NOT NULL, `laterality` TEXT NOT NULL,"
                    + " `side_mode` TEXT NOT NULL, `rest_seconds` INTEGER NOT NULL, `permanent_notes` TEXT,"
                    + " `notes` TEXT, `previous_session_exercise_id` TEXT, `started_at` INTEGER,"
                    + " PRIMARY KEY(`id`), FOREIGN KEY(`session_id`) REFERENCES `workout_session`(`id`)"
                    + " ON UPDATE NO ACTION ON DELETE CASCADE , FOREIGN KEY(`exercise_id`)"
                    + " REFERENCES `exercise`(`id`) ON UPDATE NO ACTION ON DELETE NO ACTION )");
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_session_exercise_session_id`"
                    + " ON `session_exercise` (`session_id`)");
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_session_exercise_exercise_id`"
                    + " ON `session_exercise` (`exercise_id`)");

            db.execSQL("CREATE TABLE IF NOT EXISTS `set_log` (`id` TEXT NOT NULL,"
                    + " `session_exercise_id` TEXT NOT NULL, `parent_set_id` TEXT, `position` INTEGER NOT NULL,"
                    + " `technique_id` TEXT, `planned_reps_min` INTEGER, `planned_reps_max` INTEGER,"
                    + " `planned_weight_g` INTEGER, `planned_duration_s` INTEGER,"
                    + " `planned_rest_seconds` INTEGER NOT NULL, `weight_g` INTEGER, `reps` INTEGER,"
                    + " `reps_left` INTEGER, `reps_right` INTEGER, `duration_s` INTEGER, `status` TEXT NOT NULL,"
                    + " `completed_at` INTEGER, `notes` TEXT, PRIMARY KEY(`id`),"
                    + " FOREIGN KEY(`session_exercise_id`) REFERENCES `session_exercise`(`id`)"
                    + " ON UPDATE NO ACTION ON DELETE CASCADE , FOREIGN KEY(`parent_set_id`)"
                    + " REFERENCES `set_log`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE ,"
                    + " FOREIGN KEY(`technique_id`) REFERENCES `training_technique`(`id`)"
                    + " ON UPDATE NO ACTION ON DELETE NO ACTION )");
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_set_log_session_exercise_id`"
                    + " ON `set_log` (`session_exercise_id`)");
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_set_log_parent_set_id`"
                    + " ON `set_log` (`parent_set_id`)");
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_set_log_technique_id`"
                    + " ON `set_log` (`technique_id`)");
        }
    };

    /**
     * v3 -> v4: exercise groups (superset, bi-set, tri-set, giant set — PRODUCT_SPEC section 6.3).
     *
     * <p>Only new tables and two nullable columns, so nothing existing is rewritten and every row
     * already stored stays exactly as it was: an exercise with no group reads {@code group_id
     * IS NULL}, which is what every template and session written before this migration has.
     *
     * <p>{@code ON DELETE SET NULL} on both columns is deliberate. Ungrouping is a normal edit, and
     * CASCADE there would delete the exercise along with its group — losing the user's work to fix
     * a label.
     */
    public static final Migration MIGRATION_3_4 = new Migration(3, 4) {
        @Override
        public void migrate(@NonNull SupportSQLiteDatabase db) {
            db.execSQL("CREATE TABLE IF NOT EXISTS `template_exercise_group` (`id` TEXT NOT NULL,"
                    + " `template_id` TEXT NOT NULL, `label` TEXT NOT NULL, `technique_id` TEXT,"
                    + " `rest_after_round_s` INTEGER NOT NULL, `position` INTEGER NOT NULL,"
                    + " PRIMARY KEY(`id`), FOREIGN KEY(`template_id`)"
                    + " REFERENCES `workout_template`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE ,"
                    + " FOREIGN KEY(`technique_id`) REFERENCES `training_technique`(`id`)"
                    + " ON UPDATE NO ACTION ON DELETE NO ACTION )");
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_template_exercise_group_template_id`"
                    + " ON `template_exercise_group` (`template_id`)");
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_template_exercise_group_technique_id`"
                    + " ON `template_exercise_group` (`technique_id`)");

            db.execSQL("CREATE TABLE IF NOT EXISTS `session_exercise_group` (`id` TEXT NOT NULL,"
                    + " `session_id` TEXT NOT NULL, `label` TEXT NOT NULL, `technique_id` TEXT,"
                    + " `technique_code` TEXT, `rest_after_round_s` INTEGER NOT NULL,"
                    + " `position` INTEGER NOT NULL, PRIMARY KEY(`id`), FOREIGN KEY(`session_id`)"
                    + " REFERENCES `workout_session`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE ,"
                    + " FOREIGN KEY(`technique_id`) REFERENCES `training_technique`(`id`)"
                    + " ON UPDATE NO ACTION ON DELETE NO ACTION )");
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_session_exercise_group_session_id`"
                    + " ON `session_exercise_group` (`session_id`)");
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_session_exercise_group_technique_id`"
                    + " ON `session_exercise_group` (`technique_id`)");

            db.execSQL("ALTER TABLE `template_exercise` ADD COLUMN `group_id` TEXT"
                    + " REFERENCES `template_exercise_group`(`id`)"
                    + " ON UPDATE NO ACTION ON DELETE SET NULL");
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_template_exercise_group_id`"
                    + " ON `template_exercise` (`group_id`)");

            db.execSQL("ALTER TABLE `session_exercise` ADD COLUMN `group_id` TEXT"
                    + " REFERENCES `session_exercise_group`(`id`)"
                    + " ON UPDATE NO ACTION ON DELETE SET NULL");
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_session_exercise_group_id`"
                    + " ON `session_exercise` (`group_id`)");
        }
    };

    /**
     * v4 -> v5: body measurement catalog and records (PRG-05 in Phase 5; bioimpedance-ready
     * key-value schema for Phase 11).
     *
     * <p>Only adds three new tables and seeds the {@code body_weight} metric definition; existing
     * workout templates and sessions are untouched.
     */
    public static final Migration MIGRATION_4_5 = new Migration(4, 5) {
        @Override
        public void migrate(@NonNull SupportSQLiteDatabase db) {
            db.execSQL("CREATE TABLE IF NOT EXISTS `body_metric_definition` (`id` TEXT NOT NULL,"
                    + " `code` TEXT NOT NULL, `name` TEXT NOT NULL, `unit` TEXT NOT NULL,"
                    + " `sort_order` INTEGER NOT NULL, PRIMARY KEY(`id`))");
            db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_body_metric_definition_code`"
                    + " ON `body_metric_definition` (`code`)");

            db.execSQL("CREATE TABLE IF NOT EXISTS `body_measurement` (`id` TEXT NOT NULL,"
                    + " `owner_user_id` TEXT NOT NULL, `measured_at` INTEGER NOT NULL,"
                    + " `local_date` TEXT NOT NULL, `source` TEXT NOT NULL, `device_name` TEXT,"
                    + " `notes` TEXT, `created_at` INTEGER NOT NULL, `updated_at` INTEGER NOT NULL,"
                    + " `deleted_at` INTEGER, `sync_status` TEXT NOT NULL, `server_version` INTEGER,"
                    + " PRIMARY KEY(`id`))");
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_body_measurement_owner_user_id`"
                    + " ON `body_measurement` (`owner_user_id`)");
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_body_measurement_owner_user_id_local_date`"
                    + " ON `body_measurement` (`owner_user_id`, `local_date`)");

            db.execSQL("CREATE TABLE IF NOT EXISTS `body_metric_value` (`id` TEXT NOT NULL,"
                    + " `measurement_id` TEXT NOT NULL, `metric_id` TEXT NOT NULL,"
                    + " `value` REAL NOT NULL, PRIMARY KEY(`id`),"
                    + " FOREIGN KEY(`measurement_id`) REFERENCES `body_measurement`(`id`)"
                    + " ON UPDATE NO ACTION ON DELETE CASCADE ,"
                    + " FOREIGN KEY(`metric_id`) REFERENCES `body_metric_definition`(`id`)"
                    + " ON UPDATE NO ACTION ON DELETE NO ACTION )");
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_body_metric_value_measurement_id`"
                    + " ON `body_metric_value` (`measurement_id`)");
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_body_metric_value_metric_id`"
                    + " ON `body_metric_value` (`metric_id`)");
            db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS"
                    + " `index_body_metric_value_measurement_id_metric_id`"
                    + " ON `body_metric_value` (`measurement_id`, `metric_id`)");

            db.execSQL("INSERT OR IGNORE INTO `body_metric_definition`"
                    + " (`id`, `code`, `name`, `unit`, `sort_order`)"
                    + " VALUES ('" + BodyMetricDefinitionEntity.BODY_WEIGHT_ID + "', '"
                    + BodyMetricDefinitionEntity.CODE_BODY_WEIGHT + "', '"
                    + BodyMetricDefinitionEntity.NAME_BODY_WEIGHT + "', '"
                    + BodyMetricDefinitionEntity.UNIT_GRAMS + "', 0)");
        }
    };

    /**
     * v5 -> v6: derived personal-record milestones (PRODUCT_SPEC §10).
     *
     * <p>Only adds {@code personal_record} and its indices; existing templates, sessions and body
     * measurements are untouched and existing history is backfilled from completed sessions on
     * start-up.
     */
    public static final Migration MIGRATION_5_6 = new Migration(5, 6) {
        @Override
        public void migrate(@NonNull SupportSQLiteDatabase db) {
            db.execSQL("CREATE TABLE IF NOT EXISTS `personal_record` (`id` TEXT NOT NULL,"
                    + " `owner_user_id` TEXT NOT NULL, `exercise_id` TEXT NOT NULL,"
                    + " `record_type` TEXT NOT NULL, `value` INTEGER NOT NULL, `weight_g` INTEGER,"
                    + " `reps` INTEGER, `load_basis` TEXT NOT NULL, `session_id` TEXT NOT NULL,"
                    + " `set_log_id` TEXT, `achieved_at` INTEGER NOT NULL,"
                    + " `is_baseline` INTEGER NOT NULL, PRIMARY KEY(`id`),"
                    + " FOREIGN KEY(`exercise_id`) REFERENCES `exercise`(`id`)"
                    + " ON UPDATE NO ACTION ON DELETE NO ACTION ,"
                    + " FOREIGN KEY(`session_id`) REFERENCES `workout_session`(`id`)"
                    + " ON UPDATE NO ACTION ON DELETE CASCADE ,"
                    + " FOREIGN KEY(`set_log_id`) REFERENCES `set_log`(`id`)"
                    + " ON UPDATE NO ACTION ON DELETE SET NULL )");
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_personal_record_owner_user_id`"
                    + " ON `personal_record` (`owner_user_id`)");
            db.execSQL("CREATE INDEX IF NOT EXISTS"
                    + " `index_personal_record_owner_user_id_exercise_id`"
                    + " ON `personal_record` (`owner_user_id`, `exercise_id`)");
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_personal_record_exercise_id`"
                    + " ON `personal_record` (`exercise_id`)");
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_personal_record_session_id`"
                    + " ON `personal_record` (`session_id`)");
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_personal_record_set_log_id`"
                    + " ON `personal_record` (`set_log_id`)");
        }
    };

    /**
     * v6 -> v7: training routines, daily slots, append-only schedule adjustments, weekly goals, and
     * nullable routine linkage on sessions (Phase 6, PRODUCT_SPEC §12).
     */
    public static final Migration MIGRATION_6_7 = new Migration(6, 7) {
        @Override
        public void migrate(@NonNull SupportSQLiteDatabase db) {
            db.execSQL("CREATE TABLE IF NOT EXISTS `routine` (`id` TEXT NOT NULL,"
                    + " `owner_user_id` TEXT NOT NULL, `name` TEXT NOT NULL, `kind` TEXT NOT NULL,"
                    + " `anchor_date` TEXT NOT NULL, `is_active` INTEGER NOT NULL,"
                    + " `reminder_enabled` INTEGER NOT NULL, `reminder_time` TEXT NOT NULL,"
                    + " `reminder_lead_minutes` INTEGER NOT NULL, `created_at` INTEGER NOT NULL,"
                    + " `updated_at` INTEGER NOT NULL, `deleted_at` INTEGER,"
                    + " `sync_status` TEXT NOT NULL, `server_version` INTEGER, PRIMARY KEY(`id`))");
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_routine_owner_user_id`"
                    + " ON `routine` (`owner_user_id`)");
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_routine_owner_user_id_is_active`"
                    + " ON `routine` (`owner_user_id`, `is_active`)");

            db.execSQL("CREATE TABLE IF NOT EXISTS `routine_slot` (`id` TEXT NOT NULL,"
                    + " `routine_id` TEXT NOT NULL, `day_index` INTEGER NOT NULL,"
                    + " `template_id` TEXT, `label` TEXT, PRIMARY KEY(`id`),"
                    + " FOREIGN KEY(`routine_id`) REFERENCES `routine`(`id`)"
                    + " ON UPDATE NO ACTION ON DELETE CASCADE )");
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_routine_slot_routine_id`"
                    + " ON `routine_slot` (`routine_id`)");
            db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS"
                    + " `index_routine_slot_routine_id_day_index`"
                    + " ON `routine_slot` (`routine_id`, `day_index`)");

            db.execSQL("CREATE TABLE IF NOT EXISTS `routine_adjustment` (`id` TEXT NOT NULL,"
                    + " `routine_id` TEXT NOT NULL, `kind` TEXT NOT NULL,"
                    + " `effective_date` TEXT NOT NULL, `days` INTEGER NOT NULL,"
                    + " `template_id` TEXT, `session_id` TEXT, `created_at` INTEGER NOT NULL,"
                    + " PRIMARY KEY(`id`),"
                    + " FOREIGN KEY(`routine_id`) REFERENCES `routine`(`id`)"
                    + " ON UPDATE NO ACTION ON DELETE CASCADE ,"
                    + " FOREIGN KEY(`session_id`) REFERENCES `workout_session`(`id`)"
                    + " ON UPDATE NO ACTION ON DELETE SET NULL )");
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_routine_adjustment_routine_id`"
                    + " ON `routine_adjustment` (`routine_id`)");
            db.execSQL("CREATE INDEX IF NOT EXISTS"
                    + " `index_routine_adjustment_routine_id_effective_date`"
                    + " ON `routine_adjustment` (`routine_id`, `effective_date`)");
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_routine_adjustment_session_id`"
                    + " ON `routine_adjustment` (`session_id`)");

            db.execSQL("CREATE TABLE IF NOT EXISTS `goal` (`id` TEXT NOT NULL,"
                    + " `owner_user_id` TEXT NOT NULL, `kind` TEXT NOT NULL,"
                    + " `target` INTEGER NOT NULL, `starts_on` TEXT NOT NULL,"
                    + " `ends_on` TEXT, `is_active` INTEGER NOT NULL,"
                    + " `created_at` INTEGER NOT NULL, `updated_at` INTEGER NOT NULL,"
                    + " `deleted_at` INTEGER, `sync_status` TEXT NOT NULL,"
                    + " `server_version` INTEGER, PRIMARY KEY(`id`))");
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_goal_owner_user_id`"
                    + " ON `goal` (`owner_user_id`)");
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_goal_owner_user_id_is_active`"
                    + " ON `goal` (`owner_user_id`, `is_active`)");

            db.execSQL("ALTER TABLE `workout_session` ADD COLUMN `routine_id` TEXT");
            db.execSQL("ALTER TABLE `workout_session` ADD COLUMN `routine_date` TEXT");
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_workout_session_routine_id`"
                    + " ON `workout_session` (`routine_id`)");
        }
    };

    /**
     * v7 -> v8: exercise-scope techniques on templates/sessions ({@code PIR}/{@code PIV}, Phase 2)
     * and progressive achievements ({@code achievement_definition}, {@code achievement_tier},
     * {@code user_achievement}, Phase 7, PRODUCT_SPEC §13).
     */
    public static final Migration MIGRATION_7_8 = new Migration(7, 8) {
        @Override
        public void migrate(@NonNull SupportSQLiteDatabase db) {
            db.execSQL("ALTER TABLE `template_exercise` ADD COLUMN `technique_id` TEXT"
                    + " REFERENCES `training_technique`(`id`) ON UPDATE NO ACTION ON DELETE SET NULL");
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_template_exercise_technique_id`"
                    + " ON `template_exercise` (`technique_id`)");

            db.execSQL("ALTER TABLE `session_exercise` ADD COLUMN `technique_id` TEXT");

            db.execSQL("CREATE TABLE IF NOT EXISTS `achievement_definition` (`id` TEXT NOT NULL,"
                    + " `owner_user_id` TEXT, `code` TEXT NOT NULL, `category` TEXT NOT NULL,"
                    + " `name` TEXT NOT NULL, `description` TEXT NOT NULL, `icon_key` TEXT NOT NULL,"
                    + " `rule_type` TEXT NOT NULL, `exercise_id` TEXT, `sort_order` INTEGER NOT NULL,"
                    + " `is_active` INTEGER NOT NULL, PRIMARY KEY(`id`))");
            db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_achievement_definition_code`"
                    + " ON `achievement_definition` (`code`)");
            db.execSQL("CREATE INDEX IF NOT EXISTS"
                    + " `index_achievement_definition_owner_user_id`"
                    + " ON `achievement_definition` (`owner_user_id`)");

            db.execSQL("CREATE TABLE IF NOT EXISTS `achievement_tier` (`id` TEXT NOT NULL,"
                    + " `definition_id` TEXT NOT NULL, `level` INTEGER NOT NULL,"
                    + " `name` TEXT NOT NULL, `threshold` INTEGER NOT NULL, PRIMARY KEY(`id`),"
                    + " FOREIGN KEY(`definition_id`) REFERENCES `achievement_definition`(`id`)"
                    + " ON UPDATE NO ACTION ON DELETE CASCADE )");
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_achievement_tier_definition_id`"
                    + " ON `achievement_tier` (`definition_id`)");
            db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS"
                    + " `index_achievement_tier_definition_id_level`"
                    + " ON `achievement_tier` (`definition_id`, `level`)");

            db.execSQL("CREATE TABLE IF NOT EXISTS `user_achievement` (`id` TEXT NOT NULL,"
                    + " `owner_user_id` TEXT NOT NULL, `definition_id` TEXT NOT NULL,"
                    + " `tier_id` TEXT NOT NULL, `unlocked_at` INTEGER NOT NULL,"
                    + " `session_id` TEXT, PRIMARY KEY(`id`),"
                    + " FOREIGN KEY(`definition_id`) REFERENCES `achievement_definition`(`id`)"
                    + " ON UPDATE NO ACTION ON DELETE CASCADE ,"
                    + " FOREIGN KEY(`tier_id`) REFERENCES `achievement_tier`(`id`)"
                    + " ON UPDATE NO ACTION ON DELETE CASCADE ,"
                    + " FOREIGN KEY(`session_id`) REFERENCES `workout_session`(`id`)"
                    + " ON UPDATE NO ACTION ON DELETE SET NULL )");
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_user_achievement_owner_user_id`"
                    + " ON `user_achievement` (`owner_user_id`)");
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_user_achievement_definition_id`"
                    + " ON `user_achievement` (`definition_id`)");
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_user_achievement_tier_id`"
                    + " ON `user_achievement` (`tier_id`)");
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_user_achievement_session_id`"
                    + " ON `user_achievement` (`session_id`)");
            db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS"
                    + " `index_user_achievement_owner_user_id_tier_id`"
                    + " ON `user_achievement` (`owner_user_id`, `tier_id`)");
        }
    };

    /**
     * v8 -> v9: sync cursors ({@code sync_state}), non-silent conflict archive ({@code sync_conflict}),
     * and {@code sync_status} on append-only event tables (Phase 9, docs/SYNC.md §4 and §6).
     */
    public static final Migration MIGRATION_8_9 = new Migration(8, 9) {
        @Override
        public void migrate(@NonNull SupportSQLiteDatabase db) {
            db.execSQL("CREATE TABLE IF NOT EXISTS `sync_state` (`scope` TEXT NOT NULL,"
                    + " `cursor` INTEGER NOT NULL, `last_success_at` INTEGER,"
                    + " `updated_at` INTEGER NOT NULL, PRIMARY KEY(`scope`))");

            db.execSQL("CREATE TABLE IF NOT EXISTS `sync_conflict` (`id` TEXT NOT NULL,"
                    + " `owner_user_id` TEXT NOT NULL, `entity_type` TEXT NOT NULL,"
                    + " `entity_id` TEXT NOT NULL, `strategy` TEXT NOT NULL, `local_payload` TEXT,"
                    + " `server_version` INTEGER, `summary` TEXT NOT NULL,"
                    + " `created_at` INTEGER NOT NULL, `resolved_at` INTEGER, PRIMARY KEY(`id`))");
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_sync_conflict_owner_user_id`"
                    + " ON `sync_conflict` (`owner_user_id`)");
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_sync_conflict_owner_user_id_resolved_at`"
                    + " ON `sync_conflict` (`owner_user_id`, `resolved_at`)");

            db.execSQL("ALTER TABLE `routine_adjustment`"
                    + " ADD COLUMN `sync_status` TEXT NOT NULL DEFAULT 'PENDING'");
            db.execSQL("ALTER TABLE `personal_record`"
                    + " ADD COLUMN `sync_status` TEXT NOT NULL DEFAULT 'PENDING'");
            db.execSQL("ALTER TABLE `user_achievement`"
                    + " ADD COLUMN `sync_status` TEXT NOT NULL DEFAULT 'PENDING'");
        }
    };

    /**
     * Opens the on-disk database. Called once by the AppContainer, which owns the only instance
     * (no static singleton here - ADR-0005).
     */
    public static AppDatabase open(Context context) {
        return Room.databaseBuilder(context.getApplicationContext(), AppDatabase.class, FILE_NAME)
                .addMigrations(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4, MIGRATION_4_5,
                        MIGRATION_5_6, MIGRATION_6_7, MIGRATION_7_8, MIGRATION_8_9)
                .build();
    }
}
