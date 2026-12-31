package io.github.thiagojosetj.gym.data.backup;

import android.database.Cursor;

import androidx.annotation.WorkerThread;
import androidx.sqlite.db.SupportSQLiteDatabase;
import androidx.sqlite.db.SupportSQLiteStatement;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.nio.ByteBuffer;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.CodingErrorAction;
import java.nio.charset.StandardCharsets;

import io.github.thiagojosetj.gym.data.local.AppDatabase;
import io.github.thiagojosetj.gym.data.repository.HistoryRepository;
import io.github.thiagojosetj.gym.data.seed.CatalogSeeder;
import io.github.thiagojosetj.gym.domain.model.RepRange;
import io.github.thiagojosetj.gym.domain.model.Weight;
import io.github.thiagojosetj.gym.domain.progress.BodyCompositionMetric;
import io.github.thiagojosetj.gym.domain.routine.RoutineRules;

/** A logical, versioned snapshot. The caller owns encryption and runs this on the disk executor. */
public final class DatabaseSnapshot {
    public static final int MAX_BYTES = 8 * 1024 * 1024;
    private static final int MAX_TEXT_BYTES = 1024 * 1024;
    private static final int MAGIC = 0x46475331; // FGS1
    private static final int SCHEMA = 8;
    private final AppDatabase db;

    /** Uppercase types are required; lowercase types are nullable. This is the v8 wire schema. */
    private static final Table[] TABLES = {
            new Table("app_metadata", "meta_key:S meta_value:S"),
            new Table("user_profile", "id:S display_name:s is_local:I remote_user_id:s created_at:I updated_at:I"),
            new Table("muscle", "id:S parent_id:s code:S name:S sort_order:I"),
            new Table("equipment", "id:S code:S name:S sort_order:I"),
            new Table("training_technique", "id:S owner_user_id:s code:S name:S scope:S counts_as_working_set:I description:s instructions:s params_schema:s sort_order:I is_active:I created_at:I updated_at:I"),
            new Table("exercise", "id:S owner_user_id:s code:s name:S aliases:s search_text:S description:s instructions:s tips:s common_mistakes:s notes:s tracking_type:S load_basis:S implement_count:I laterality:S is_active:I created_at:I updated_at:I deleted_at:i sync_status:S server_version:i"),
            new Table("exercise_muscle", "exercise_id:S muscle_id:S role:S sort_order:I"),
            new Table("exercise_equipment", "exercise_id:S equipment_id:S is_primary:I"),
            new Table("workout_template", "id:S owner_user_id:S name:S description:s notes:s sort_order:I archived_at:i origin:S origin_template_id:s created_at:I updated_at:I deleted_at:i sync_status:S server_version:i"),
            new Table("template_exercise_group", "id:S template_id:S label:S technique_id:s rest_after_round_s:I position:I"),
            new Table("template_exercise", "id:S template_id:S exercise_id:S group_id:s technique_id:s position:I rest_seconds:I notes:s side_mode:S"),
            new Table("template_set", "id:S template_exercise_id:S position:I target_reps_min:i target_reps_max:i target_weight_g:i target_duration_s:i rest_seconds:i technique_id:s"),
            new Table("user_setting", "owner_user_id:S setting_key:S value:S updated_at:I sync_status:S"),
            new Table("workout_session", "routine_id:s routine_date:s id:S owner_user_id:S template_id:s name:S notes:s status:S started_at:I ended_at:i time_zone:S local_date:S total_paused_ms:I rating:i rest_set_log_id:s rest_ends_at:i rest_remaining_ms_when_paused:i created_at:I updated_at:I deleted_at:i sync_status:S server_version:i"),
            new Table("session_pause", "id:S session_id:S started_at:I ended_at:i"),
            new Table("session_exercise_group", "id:S session_id:S label:S technique_id:s technique_code:s rest_after_round_s:I position:I"),
            new Table("session_exercise", "id:S session_id:S group_id:s exercise_id:S template_exercise_id:s exercise_technique_id:s exercise_technique_code:s exercise_technique_name:s position:I exercise_name:S tracking_type:S load_basis:S implement_count:I laterality:S side_mode:S rest_seconds:I permanent_notes:s notes:s previous_session_exercise_id:s started_at:i"),
            new Table("set_log", "id:S session_exercise_id:S parent_set_id:s position:I technique_id:s planned_reps_min:i planned_reps_max:i planned_weight_g:i planned_duration_s:i planned_rest_seconds:I weight_g:i reps:i reps_left:i reps_right:i duration_s:i status:S completed_at:i notes:s"),
            new Table("body_metric_definition", "id:S code:S name:S unit:S sort_order:I"),
            new Table("body_measurement", "id:S owner_user_id:S measured_at:I offset_seconds:I local_date:S source:S device_name:s notes:s created_at:I updated_at:I deleted_at:i sync_status:S server_version:i"),
            new Table("body_metric_value", "id:S measurement_id:S metric_id:S value:R"),
            new Table("achievement_definition", "id:S owner_user_id:s code:S category:S name:S description:S icon_key:S rule_type:S rule_params:S sort_order:I is_active:I"),
            new Table("achievement_tier", "id:S definition_id:S level:I name:S threshold:I"),
            new Table("user_achievement", "id:S owner_user_id:S definition_id:S tier_id:S unlocked_at:I session_id:s session_date:s"),
            new Table("routine", "id:S owner_user_id:S name:S kind:S anchor_date:S is_active:I reminder_enabled:I reminder_time:S reminder_lead_minutes:I created_at:I updated_at:I deleted_at:i sync_status:S server_version:i"),
            new Table("routine_slot", "id:S routine_id:S day_index:I template_id:s label:s"),
            new Table("routine_adjustment", "id:S routine_id:S kind:S effective_date:S days:I template_id:s session_id:s created_at:I"),
            new Table("goal", "id:S owner_user_id:S kind:S target:I starts_on:S ends_on:s is_active:I created_at:I updated_at:I deleted_at:i sync_status:S server_version:i"),
    };

    public DatabaseSnapshot(AppDatabase db) {
        this.db = db;
    }

    public static final class Occupied extends IllegalStateException {
        public Occupied() { super("The database has personal data or an active workout"); }
    }

    @WorkerThread
    public byte[] exportData() {
        return db.runInTransaction(() -> {
            SupportSQLiteDatabase sql = db.getOpenHelper().getReadableDatabase();
            requireSchema(sql);
            requireNoActiveWorkout(sql);
            validate(sql);
            BoundedOutput buffer = new BoundedOutput();
            try (DataOutputStream out = new DataOutputStream(buffer)) {
                out.writeInt(MAGIC);
                out.writeInt(SCHEMA);
                for (Table table : TABLES) {
                    try (Cursor rows = sql.query(table.select)) {
                        while (rows.moveToNext()) {
                            out.writeByte(1);
                            for (int i = 0; i < table.types.length; i++) {
                                writeValue(out, rows, i, table.types[i]);
                            }
                        }
                    }
                    out.writeByte(0);
                }
                return buffer.bytes();
            } catch (IOException failure) {
                throw new IllegalArgumentException("Snapshot is too large or invalid", failure);
            }
        });
    }

    @WorkerThread
    public void restore(byte[] data) {
        if (data == null || data.length > MAX_BYTES || data.length < 8) {
            throw invalid();
        }
        db.runInTransaction(() -> {
            SupportSQLiteDatabase sql = db.getOpenHelper().getWritableDatabase();
            requireSchema(sql);
            requireEmpty(sql);
            // The two self-referential tables need not be ordered parents-first in a snapshot.
            // Keep foreign keys enabled; postpone their checks until all rows have been inserted.
            sql.execSQL("PRAGMA defer_foreign_keys = ON");
            try (DataInputStream in = new DataInputStream(new ByteArrayInputStream(data))) {
                if (in.readInt() != MAGIC || in.readInt() != SCHEMA) throw invalid();
                for (int i = TABLES.length - 1; i >= 0; i--) {
                    sql.execSQL("DELETE FROM " + TABLES[i].name);
                }
                for (Table table : TABLES) {
                    try (SupportSQLiteStatement insert = sql.compileStatement(table.insert)) {
                        for (;;) {
                            int marker = in.readUnsignedByte();
                            if (marker == 0) break;
                            if (marker != 1) throw invalid();
                            insert.clearBindings();
                            for (int i = 0; i < table.types.length; i++) {
                                readValue(in, insert, i + 1, table.types[i]);
                            }
                            insert.executeInsert();
                        }
                    }
                }
                if (in.read() != -1) throw invalid();
                validate(sql);
                requireNoActiveWorkout(sql);
            } catch (IOException failure) {
                throw new IllegalArgumentException("Invalid snapshot", failure);
            }
        });
    }

    private static void requireSchema(SupportSQLiteDatabase sql) {
        if (AppDatabase.VERSION != SCHEMA || sql.getVersion() != SCHEMA
                || scalar(sql, "PRAGMA foreign_keys") != 1) {
            throw new IllegalStateException("Unsupported database version or configuration");
        }
    }

    private static void requireNoActiveWorkout(SupportSQLiteDatabase sql) {
        if (exists(sql, "SELECT 1 FROM workout_session WHERE status = 'ACTIVE'")) {
            throw new Occupied();
        }
    }

    private static void requireEmpty(SupportSQLiteDatabase sql) {
        requireNoActiveWorkout(sql);
        String[] personal = {"workout_template", "workout_session", "body_measurement",
                "user_achievement", "routine", "goal", "user_setting"};
        for (String table : personal) {
            if (exists(sql, "SELECT 1 FROM " + table)) throw new Occupied();
        }
        for (String table : new String[]{"exercise", "training_technique", "achievement_definition"}) {
            if (exists(sql, "SELECT 1 FROM " + table + " WHERE owner_user_id IS NOT NULL")) {
                throw new Occupied();
            }
        }
        if (scalar(sql, "SELECT COUNT(*) FROM user_profile") > 1
                || exists(sql, "SELECT 1 FROM user_profile WHERE display_name IS NOT NULL"
                        + " OR is_local != 1 OR remote_user_id IS NOT NULL")) {
            throw new Occupied();
        }
    }

    private static void validate(SupportSQLiteDatabase sql) {
        if (scalar(sql, "SELECT COUNT(*) FROM user_profile") != 1
                || scalar(sql, "SELECT COUNT(*) FROM user_profile u JOIN app_metadata m"
                        + " ON m.meta_key = 'current_user_id' AND m.meta_value = u.id"
                        + " WHERE u.id != '' AND u.is_local = 1 AND u.remote_user_id IS NULL") != 1
                || !validCatalogVersion(sql)) {
            throw invalid();
        }
        for (String table : new String[]{"exercise", "training_technique", "achievement_definition",
                "workout_template", "workout_session", "body_measurement", "user_achievement",
                "routine", "goal", "user_setting"}) {
            if (exists(sql, "SELECT 1 FROM " + table + " WHERE owner_user_id IS NOT NULL"
                    + " AND owner_user_id != (SELECT id FROM user_profile)")) throw invalid();
        }
        for (String table : new String[]{"exercise", "session_exercise"}) {
            if (exists(sql, "SELECT 1 FROM " + table + " WHERE tracking_type NOT IN"
                    + " ('WEIGHT_REPS','BODYWEIGHT_REPS','REPS_ONLY','DURATION','WEIGHT_DURATION')"
                    + " OR load_basis NOT IN ('TOTAL','PER_IMPLEMENT')"
                    + " OR laterality NOT IN ('BILATERAL','UNILATERAL')"
                    + " OR implement_count < 1 OR implement_count > 2147483647")) throw invalid();
        }
        for (String table : new String[]{"template_exercise", "session_exercise"}) {
            if (exists(sql, "SELECT 1 FROM " + table + " WHERE side_mode NOT IN ('COMBINED','PER_SIDE')")) {
                throw invalid();
            }
        }
        for (String table : new String[]{"exercise", "workout_template", "workout_session", "body_measurement",
                "routine", "goal", "user_setting"}) {
            if (exists(sql, "SELECT 1 FROM " + table + " WHERE sync_status NOT IN ('PENDING','SYNCED')")) {
                throw invalid();
            }
        }
        if (exists(sql, "SELECT 1 FROM training_technique WHERE scope NOT IN ('SET','EXERCISE','GROUP')")
                || exists(sql, "SELECT 1 FROM exercise_muscle WHERE role NOT IN ('PRIMARY','SECONDARY')")
                || exists(sql, "SELECT 1 FROM workout_template WHERE origin NOT IN ('CREATED','DUPLICATED','IMPORTED')")
                || exists(sql, "SELECT 1 FROM set_log WHERE status NOT IN ('PENDING','COMPLETED','SKIPPED')")
                || exists(sql, "SELECT 1 FROM routine WHERE kind NOT IN ('WEEKLY','CYCLE')")
                || exists(sql, "SELECT 1 FROM routine_adjustment WHERE kind NOT IN ('SHIFT','SKIP','SUBSTITUTE')")) {
            throw invalid();
        }
        validateWorkoutValues(sql);
        validateMeasurements(sql);
        validateCalendar(sql);
        if (exists(sql, "PRAGMA foreign_key_check")
                || !exists(sql, "SELECT 1 FROM exercise WHERE owner_user_id IS NULL AND is_active = 1")
                || exists(sql, "SELECT 1 FROM set_log WHERE ABS(weight_g * 1.0) > " + Weight.MAX_ABS_GRAMS
                    + " OR ABS(planned_weight_g * 1.0) > " + Weight.MAX_ABS_GRAMS)
                || exists(sql, "SELECT 1 FROM template_set WHERE ABS(target_weight_g * 1.0) > "
                    + Weight.MAX_ABS_GRAMS)
                || exists(sql, "SELECT 1 FROM workout_session WHERE status NOT IN ('ACTIVE','COMPLETED','DISCARDED')")
                || exists(sql, "SELECT 1 FROM body_measurement WHERE source NOT IN ('MANUAL','MANUAL_COMPOSITION')"
                        + " OR offset_seconds NOT BETWEEN -64800 AND 64800")
                || exists(sql, "SELECT 1 FROM set_log s JOIN set_log p ON p.id = s.parent_set_id"
                        + " WHERE s.session_exercise_id != p.session_exercise_id OR p.parent_set_id IS NOT NULL")
                || exists(sql, "SELECT 1 FROM template_exercise e JOIN template_exercise_group g ON g.id = e.group_id"
                        + " WHERE e.template_id != g.template_id")
                || exists(sql, "SELECT 1 FROM session_exercise e JOIN session_exercise_group g ON g.id = e.group_id"
                        + " WHERE e.session_id != g.session_id")
                || exists(sql, "SELECT 1 FROM user_achievement a JOIN achievement_tier t ON t.id = a.tier_id"
                        + " WHERE a.definition_id != t.definition_id")) {
            throw invalid();
        }
    }

    // Check the stored integers before Room narrows them to Java int.
    private static void validateWorkoutValues(SupportSQLiteDatabase sql) {
        if (exists(sql, "SELECT 1 FROM workout_session WHERE rating NOT BETWEEN "
                + HistoryRepository.MIN_RATING + " AND " + HistoryRepository.MAX_RATING)
                || exists(sql, "SELECT 1 FROM routine WHERE reminder_lead_minutes NOT BETWEEN 0 AND "
                        + RoutineRules.MAX_REMINDER_LEAD_MINUTES)
                || exists(sql, "SELECT 1 FROM routine_slot WHERE day_index < 0 OR day_index >= "
                        + RoutineRules.MAX_CYCLE_DAYS)
                || exists(sql, "SELECT 1 FROM routine r LEFT JOIN routine_slot d ON d.routine_id = r.id"
                        + " WHERE r.is_active = 1 AND r.deleted_at IS NULL GROUP BY r.id, r.kind"
                        + " HAVING COUNT(NULLIF(TRIM(d.template_id), '')) = 0"
                        + " OR COUNT(DISTINCT d.day_index) != COUNT(d.id)"
                        + " OR MAX(d.day_index) != COUNT(d.id) - 1"
                        + " OR (r.kind = 'WEEKLY' AND COUNT(d.id) != " + RoutineRules.WEEKLY_DAYS + ")")
                || exists(sql, "SELECT 1 FROM goal WHERE kind = 'SESSIONS_PER_WEEK' AND target NOT BETWEEN "
                        + RoutineRules.MIN_WEEKLY_GOAL + " AND " + RoutineRules.MAX_WEEKLY_GOAL)
                || exists(sql, "SELECT 1 FROM session_exercise e WHERE e.exercise_technique_id IS NOT NULL"
                        + " AND NOT EXISTS (SELECT 1 FROM training_technique t WHERE t.id = e.exercise_technique_id)")) {
            throw invalid();
        }
        // Preserve optional bounds. A single bound in an older plan is still meaningful.
        if (exists(sql, "SELECT 1 FROM (SELECT target_reps_min AS low, target_reps_max AS high FROM template_set"
                + " UNION ALL SELECT planned_reps_min, planned_reps_max FROM set_log)"
                + " WHERE low NOT BETWEEN 1 AND " + RepRange.MAX_REPS
                + " OR high NOT BETWEEN 1 AND " + RepRange.MAX_REPS + " OR low > high")) {
            throw invalid();
        }
    }

    private static void validateCalendar(SupportSQLiteDatabase sql) {
        try (Cursor dates = sql.query("SELECT local_date FROM workout_session UNION SELECT routine_date FROM workout_session"
                + " UNION SELECT local_date FROM body_measurement UNION SELECT session_date FROM user_achievement"
                + " UNION SELECT effective_date FROM routine_adjustment UNION SELECT anchor_date FROM routine");
             Cursor goals = sql.query("SELECT starts_on, ends_on FROM goal");
             Cursor reminders = sql.query("SELECT DISTINCT reminder_time FROM routine");
             Cursor zones = sql.query("SELECT DISTINCT time_zone FROM workout_session")) {
            while (dates.moveToNext()) if (!dates.isNull(0)) java.time.LocalDate.parse(dates.getString(0));
            while (goals.moveToNext()) {
                java.time.LocalDate start = java.time.LocalDate.parse(goals.getString(0));
                if (!goals.isNull(1) && java.time.LocalDate.parse(goals.getString(1)).isBefore(start)) {
                    throw invalid();
                }
            }
            while (reminders.moveToNext()) java.time.LocalTime.parse(reminders.getString(0));
            while (zones.moveToNext()) java.time.ZoneId.of(zones.getString(0));
        } catch (java.time.DateTimeException error) {
            throw invalid();
        }
    }

    private static void validateMeasurements(SupportSQLiteDatabase sql) {
        try (Cursor rows = sql.query("SELECT m.source, d.code, d.unit, v.value FROM body_measurement m"
                + " LEFT JOIN body_metric_value v ON m.id = v.measurement_id"
                + " LEFT JOIN body_metric_definition d ON v.metric_id = d.id")) {
            while (rows.moveToNext()) {
                String code = rows.getString(1);
                if (code == null || ("MANUAL".equals(rows.getString(0)) && !"WEIGHT".equals(code))) {
                    throw invalid();
                }
                double value = rows.getDouble(3);
                if (value != (long) value) throw invalid();
                BodyCompositionMetric.validate(java.util.Collections.singletonMap(code, (long) value));
                for (BodyCompositionMetric metric : BodyCompositionMetric.all()) {
                    if (metric.code().equals(code) && !metric.unit().equals(rows.getString(2))) throw invalid();
                }
            }
        }
    }

    private static boolean validCatalogVersion(SupportSQLiteDatabase sql) {
        try (Cursor cursor = sql.query("SELECT meta_value FROM app_metadata WHERE meta_key = 'catalog_version'")) {
            if (!cursor.moveToFirst()) return false;
            try {
                return Integer.parseInt(cursor.getString(0)) == CatalogSeeder.BUNDLED_VERSION;
            } catch (NumberFormatException invalid) {
                return false;
            }
        }
    }

    private static boolean exists(SupportSQLiteDatabase sql, String query) {
        try (Cursor cursor = sql.query(query)) {
            return cursor.moveToFirst();
        }
    }

    private static long scalar(SupportSQLiteDatabase sql, String query) {
        try (Cursor cursor = sql.query(query)) {
            if (!cursor.moveToFirst()) throw invalid();
            return cursor.getLong(0);
        }
    }

    private static void writeValue(DataOutputStream out, Cursor row, int column, char type)
            throws IOException {
        if (row.isNull(column)) {
            if (Character.isUpperCase(type)) throw invalid();
            out.writeByte(0);
            return;
        }
        out.writeByte(1);
        switch (Character.toLowerCase(type)) {
            case 's':
                if (row.getType(column) != Cursor.FIELD_TYPE_STRING) throw invalid();
                String text = row.getString(column);
                if (text.length() > MAX_TEXT_BYTES) throw invalid();
                byte[] bytes = text.getBytes(StandardCharsets.UTF_8);
                if (bytes.length > MAX_TEXT_BYTES) throw invalid();
                out.writeInt(bytes.length);
                out.write(bytes);
                break;
            case 'i':
                if (row.getType(column) != Cursor.FIELD_TYPE_INTEGER) throw invalid();
                out.writeLong(row.getLong(column));
                break;
            case 'r':
                if (row.getType(column) != Cursor.FIELD_TYPE_FLOAT
                        && row.getType(column) != Cursor.FIELD_TYPE_INTEGER) throw invalid();
                double number = row.getDouble(column);
                if (!Double.isFinite(number)) throw invalid();
                out.writeDouble(number);
                break;
            default: throw invalid();
        }
    }

    private static void readValue(DataInputStream in, SupportSQLiteStatement insert, int column,
                                  char type) throws IOException {
        int present = in.readUnsignedByte();
        if (present == 0) {
            if (Character.isUpperCase(type)) throw invalid();
            insert.bindNull(column);
            return;
        }
        if (present != 1) throw invalid();
        switch (Character.toLowerCase(type)) {
            case 's':
                int length = in.readInt();
                if (length < 0 || length > MAX_TEXT_BYTES || length > in.available()) throw invalid();
                byte[] bytes = new byte[length];
                in.readFully(bytes);
                insert.bindString(column, decode(bytes));
                break;
            case 'i': insert.bindLong(column, in.readLong()); break;
            case 'r':
                double number = in.readDouble();
                if (!Double.isFinite(number)) throw invalid();
                insert.bindDouble(column, number);
                break;
            default: throw invalid();
        }
    }

    private static String decode(byte[] bytes) throws CharacterCodingException {
        return StandardCharsets.UTF_8.newDecoder().onMalformedInput(CodingErrorAction.REPORT)
                .onUnmappableCharacter(CodingErrorAction.REPORT).decode(ByteBuffer.wrap(bytes)).toString();
    }

    private static IllegalArgumentException invalid() {
        return new IllegalArgumentException("Invalid snapshot");
    }

    private static final class Table {
        final String name;
        final char[] types;
        final String select;
        final String insert;

        Table(String name, String spec) {
            this.name = name;
            String[] fields = spec.split(" ");
            types = new char[fields.length];
            StringBuilder columns = new StringBuilder();
            StringBuilder placeholders = new StringBuilder();
            for (int i = 0; i < fields.length; i++) {
                if (i != 0) {
                    columns.append(',');
                    placeholders.append(',');
                }
                String[] field = fields[i].split(":");
                columns.append('`').append(field[0]).append('`');
                placeholders.append('?');
                types[i] = field[1].charAt(0);
            }
            select = "SELECT " + columns + " FROM " + name + " ORDER BY " + columns;
            insert = "INSERT INTO " + name + " (" + columns + ") VALUES (" + placeholders + ")";
        }
    }

    private static final class BoundedOutput extends OutputStream {
        private final ByteArrayOutputStream buffer = new ByteArrayOutputStream();

        @Override public void write(int value) throws IOException {
            reserve(1);
            buffer.write(value);
        }

        @Override public void write(byte[] bytes, int offset, int length) throws IOException {
            reserve(length);
            buffer.write(bytes, offset, length);
        }

        private void reserve(int length) throws IOException {
            if (length > MAX_BYTES - buffer.size()) throw new IOException("Snapshot exceeds limit");
        }

        byte[] bytes() { return buffer.toByteArray(); }
    }
}
