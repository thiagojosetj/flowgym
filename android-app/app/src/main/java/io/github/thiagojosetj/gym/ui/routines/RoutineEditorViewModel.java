package io.github.thiagojosetj.gym.ui.routines;

import androidx.annotation.Nullable;
import androidx.lifecycle.LiveData;
import androidx.lifecycle.MutableLiveData;
import androidx.lifecycle.ViewModel;

import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import io.github.thiagojosetj.gym.R;
import io.github.thiagojosetj.gym.core.Event;
import io.github.thiagojosetj.gym.data.repository.RoutineRepository;
import io.github.thiagojosetj.gym.data.repository.TemplateRepository;
import io.github.thiagojosetj.gym.domain.routine.Routine;
import io.github.thiagojosetj.gym.domain.routine.RoutineKind;
import io.github.thiagojosetj.gym.domain.routine.RoutineReminderConfig;
import io.github.thiagojosetj.gym.domain.routine.RoutineRules;
import io.github.thiagojosetj.gym.domain.routine.RoutineSlot;
import io.github.thiagojosetj.gym.domain.template.TemplateSummary;
import io.github.thiagojosetj.gym.ui.common.Today;

/**
 * Draft state and persistence orchestration for creating or editing a workout routine
 * (`ROU-01` weekly fixed, `ROU-02` cyclic, `ROU-04` reminder).
 */
public final class RoutineEditorViewModel extends ViewModel {

    public record DraftState(
            @Nullable String routineId,
            String name,
            RoutineKind kind,
            LocalDate anchorDate,
            List<RoutineSlot> slots,
            boolean reminderEnabled,
            LocalTime reminderTime,
            int reminderLeadMinutes,
            boolean active) {

        public DraftState {
            slots = Collections.unmodifiableList(new ArrayList<>(slots));
        }

        public boolean isEdit() {
            return routineId != null;
        }
    }

    private final RoutineRepository routines;
    private final LiveData<List<TemplateSummary>> templates;
    private final MutableLiveData<DraftState> draft = new MutableLiveData<>();
    private final MutableLiveData<Event<Boolean>> saved = new MutableLiveData<>();
    private final MutableLiveData<Event<Integer>> error = new MutableLiveData<>();
    private boolean loading;
    private boolean loadFailed;
    private boolean saving;

    public RoutineEditorViewModel(RoutineRepository routines, TemplateRepository templateRepo,
                                  Clock clock, ZoneId zone, @Nullable String routineId) {
        this.routines = routines;
        this.templates = templateRepo.observeTemplates();

        LocalDate today = Today.of(clock, zone);
        DraftState initial = new DraftState(
                null,
                "",
                RoutineKind.WEEKLY,
                today,
                restSlots(RoutineRules.WEEKLY_DAYS),
                false,
                LocalTime.of(7, 30),
                15,
                true);
        draft.setValue(initial);

        if (routineId != null && !routineId.trim().isEmpty()) {
            loading = true;
            routines.loadRoutine(routineId.trim(), loaded -> {
                loading = false;
                loadFailed = false;
                Routine r = loaded.routine();
                draft.setValue(new DraftState(
                        r.id(),
                        r.name(),
                        r.kind(),
                        r.anchorDate(),
                        r.slots(),
                        loaded.reminder().enabled(),
                        loaded.reminder().reminderTime(),
                        loaded.reminder().leadMinutes(),
                        loaded.active()));
            }, err -> {
                loading = false;
                loadFailed = true;
                error.setValue(new Event<>(R.string.routine_error_action_failed));
            });
        }
    }

    public LiveData<List<TemplateSummary>> templates() {
        return templates;
    }

    public LiveData<DraftState> draft() {
        return draft;
    }

    public LiveData<Event<Boolean>> saved() {
        return saved;
    }

    public LiveData<Event<Integer>> error() {
        return error;
    }

    public void setName(String name) {
        DraftState cur = current();
        if (name.equals(cur.name())) {
            return;
        }
        draft.setValue(new DraftState(cur.routineId(), name, cur.kind(), cur.anchorDate(),
                cur.slots(), cur.reminderEnabled(), cur.reminderTime(),
                cur.reminderLeadMinutes(), cur.active()));
    }

    public void setKind(RoutineKind nextKind) {
        DraftState cur = current();
        if (nextKind == cur.kind()) {
            return;
        }
        List<RoutineSlot> nextSlots;
        if (nextKind == RoutineKind.WEEKLY) {
            nextSlots = resizeSlots(cur.slots(), RoutineRules.WEEKLY_DAYS);
        } else {
            // Leaving 7 empty weekly slots? Default cyclic start to 3 days for convenience if all rest.
            boolean anyWorkout = false;
            for (RoutineSlot slot : cur.slots()) {
                if (slot.isWorkout()) {
                    anyWorkout = true;
                    break;
                }
            }
            nextSlots = anyWorkout ? cur.slots() : restSlots(3);
        }
        draft.setValue(new DraftState(cur.routineId(), cur.name(), nextKind, cur.anchorDate(),
                nextSlots, cur.reminderEnabled(), cur.reminderTime(),
                cur.reminderLeadMinutes(), cur.active()));
    }

    public void setAnchorDate(LocalDate date) {
        DraftState cur = current();
        draft.setValue(new DraftState(cur.routineId(), cur.name(), cur.kind(), date,
                cur.slots(), cur.reminderEnabled(), cur.reminderTime(),
                cur.reminderLeadMinutes(), cur.active()));
    }

    public void setSlot(int dayIndex, @Nullable String templateId, @Nullable String label) {
        DraftState cur = current();
        if (dayIndex < 0 || dayIndex >= cur.slots().size()) {
            return;
        }
        List<RoutineSlot> next = new ArrayList<>(cur.slots());
        next.set(dayIndex, templateId == null
                ? RoutineSlot.rest(dayIndex, null)
                : RoutineSlot.workout(dayIndex, templateId, label));
        draft.setValue(new DraftState(cur.routineId(), cur.name(), cur.kind(), cur.anchorDate(),
                next, cur.reminderEnabled(), cur.reminderTime(),
                cur.reminderLeadMinutes(), cur.active()));
    }

    public void addCycleDay() {
        DraftState cur = current();
        if (cur.kind() != RoutineKind.CYCLE || cur.slots().size() >= RoutineRules.MAX_CYCLE_DAYS) {
            return;
        }
        List<RoutineSlot> next = new ArrayList<>(cur.slots());
        next.add(RoutineSlot.rest(next.size(), null));
        draft.setValue(new DraftState(cur.routineId(), cur.name(), cur.kind(), cur.anchorDate(),
                next, cur.reminderEnabled(), cur.reminderTime(),
                cur.reminderLeadMinutes(), cur.active()));
    }

    public void removeLastCycleDay() {
        DraftState cur = current();
        if (cur.kind() != RoutineKind.CYCLE || cur.slots().size() <= 1) {
            return;
        }
        List<RoutineSlot> next = new ArrayList<>(cur.slots());
        next.remove(next.size() - 1);
        draft.setValue(new DraftState(cur.routineId(), cur.name(), cur.kind(), cur.anchorDate(),
                next, cur.reminderEnabled(), cur.reminderTime(),
                cur.reminderLeadMinutes(), cur.active()));
    }

    public void setReminderEnabled(boolean enabled) {
        DraftState cur = current();
        if (enabled == cur.reminderEnabled()) {
            return;
        }
        draft.setValue(new DraftState(cur.routineId(), cur.name(), cur.kind(), cur.anchorDate(),
                cur.slots(), enabled, cur.reminderTime(), cur.reminderLeadMinutes(), cur.active()));
    }

    public void setActive(boolean active) {
        DraftState cur = current();
        if (active == cur.active()) {
            return;
        }
        draft.setValue(new DraftState(cur.routineId(), cur.name(), cur.kind(), cur.anchorDate(),
                cur.slots(), cur.reminderEnabled(), cur.reminderTime(),
                cur.reminderLeadMinutes(), active));
    }

    public void save(String rawName, LocalTime reminderTime, int leadMinutes) {
        if (saving || loading) {
            return;
        }
        if (loadFailed) {
            error.setValue(new Event<>(R.string.routine_error_action_failed));
            return;
        }
        saving = true;
        DraftState cur = current();
        RoutineReminderConfig config = new RoutineReminderConfig(
                cur.reminderEnabled(), reminderTime, leadMinutes);
        routines.saveRoutine(cur.routineId(), rawName, cur.kind(), cur.anchorDate(), cur.slots(),
                config, cur.active(),
                id -> saved.setValue(new Event<>(true)),
                err -> {
                    saving = false;
                    error.setValue(new Event<>(R.string.routine_error_action_failed));
                });
    }

    private DraftState current() {
        DraftState value = draft.getValue();
        if (value == null) {
            throw new IllegalStateException("Draft not initialized");
        }
        return value;
    }

    private static List<RoutineSlot> restSlots(int count) {
        List<RoutineSlot> list = new ArrayList<>(count);
        for (int i = 0; i < count; i++) {
            list.add(RoutineSlot.rest(i, null));
        }
        return list;
    }

    private static List<RoutineSlot> resizeSlots(List<RoutineSlot> source, int targetSize) {
        List<RoutineSlot> result = new ArrayList<>(targetSize);
        for (int i = 0; i < targetSize; i++) {
            if (i < source.size()) {
                RoutineSlot existing = source.get(i);
                result.add(existing.templateId() == null
                        ? RoutineSlot.rest(i, existing.label())
                        : RoutineSlot.workout(i, existing.templateId(), existing.label()));
            } else {
                result.add(RoutineSlot.rest(i, null));
            }
        }
        return result;
    }
}
