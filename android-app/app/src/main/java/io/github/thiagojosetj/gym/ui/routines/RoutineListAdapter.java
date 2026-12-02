package io.github.thiagojosetj.gym.ui.routines;

import android.content.res.Resources;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.DiffUtil;
import androidx.recyclerview.widget.ListAdapter;
import androidx.recyclerview.widget.RecyclerView;

import java.util.Locale;
import java.util.Objects;
import java.util.concurrent.Executor;

import io.github.thiagojosetj.gym.R;
import io.github.thiagojosetj.gym.data.repository.RoutineRepository;
import io.github.thiagojosetj.gym.databinding.ItemRoutineBinding;
import io.github.thiagojosetj.gym.domain.routine.Routine;
import io.github.thiagojosetj.gym.domain.routine.RoutineKind;
import io.github.thiagojosetj.gym.domain.routine.RoutineReminderConfig;
import io.github.thiagojosetj.gym.domain.routine.RoutineSlot;
import io.github.thiagojosetj.gym.ui.common.ListDiffing;

/** Renders weekly and cyclic routines with activation, edit, and delete controls. */
final class RoutineListAdapter
        extends ListAdapter<RoutineRepository.SavedRoutine, RoutineListAdapter.Holder> {

    interface Listener {
        void onToggleActive(RoutineRepository.SavedRoutine item);

        void onEdit(RoutineRepository.SavedRoutine item);

        void onShare(RoutineRepository.SavedRoutine item);

        void onDelete(RoutineRepository.SavedRoutine item);
    }

    private final Listener listener;

    RoutineListAdapter(Listener listener, Executor diffExecutor) {
        super(ListDiffing.config(DIFF, diffExecutor));
        this.listener = listener;
    }

    @NonNull
    @Override
    public Holder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        ItemRoutineBinding binding = ItemRoutineBinding.inflate(
                LayoutInflater.from(parent.getContext()), parent, false);
        return new Holder(binding, listener);
    }

    @Override
    public void onBindViewHolder(@NonNull Holder holder, int position) {
        holder.bind(getItem(position));
    }

    static final class Holder extends RecyclerView.ViewHolder {

        private final ItemRoutineBinding views;
        private RoutineRepository.SavedRoutine current;

        Holder(ItemRoutineBinding views, Listener listener) {
            super(views.getRoot());
            this.views = views;
            views.buttonToggleActive.setOnClickListener(v -> {
                if (current != null) {
                    listener.onToggleActive(current);
                }
            });
            views.buttonEdit.setOnClickListener(v -> {
                if (current != null) {
                    listener.onEdit(current);
                }
            });
            views.buttonShare.setOnClickListener(v -> {
                if (current != null) {
                    listener.onShare(current);
                }
            });
            views.buttonDelete.setOnClickListener(v -> {
                if (current != null) {
                    listener.onDelete(current);
                }
            });
        }

        void bind(RoutineRepository.SavedRoutine item) {
            this.current = item;
            Resources res = itemView.getResources();
            Locale locale = res.getConfiguration().getLocales().get(0);
            Routine routine = item.routine();
            views.routineName.setText(routine.name());
            views.routineActiveBadge.setVisibility(item.active() ? View.VISIBLE : View.GONE);
            views.buttonToggleActive.setText(item.active()
                    ? R.string.routine_action_deactivate
                    : R.string.routine_action_activate);

            String kindLabel = routine.kind() == RoutineKind.WEEKLY
                    ? res.getString(R.string.routine_editor_kind_weekly)
                    : res.getQuantityString(R.plurals.routine_cycle_days_count,
                            routine.cycleLength(), routine.cycleLength());
            int workoutDays = 0;
            for (RoutineSlot slot : routine.slots()) {
                if (slot.isWorkout()) {
                    workoutDays++;
                }
            }
            String workoutsLabel = res.getQuantityString(
                    R.plurals.routine_workout_days_count, workoutDays, workoutDays);
            String anchor = SchedulePreviewFormatter.shortDate(routine.anchorDate(), locale);
            views.routineSummary.setText(res.getString(
                    R.string.routine_summary_line, kindLabel, workoutsLabel, anchor));

            RoutineReminderConfig reminder = item.reminder();
            if (reminder.enabled()) {
                String timeText = String.format(locale, "%02d:%02d",
                        reminder.reminderTime().getHour(), reminder.reminderTime().getMinute());
                views.routineReminder.setText(res.getString(
                        R.string.routine_reminder_summary_on, timeText, reminder.leadMinutes()));
            } else {
                views.routineReminder.setText(R.string.routine_reminder_summary_off);
            }
        }
    }

    private static final DiffUtil.ItemCallback<RoutineRepository.SavedRoutine> DIFF =
            new DiffUtil.ItemCallback<>() {
                @Override
                public boolean areItemsTheSame(@NonNull RoutineRepository.SavedRoutine a,
                                               @NonNull RoutineRepository.SavedRoutine b) {
                    return a.routine().id().equals(b.routine().id());
                }

                @Override
                public boolean areContentsTheSame(@NonNull RoutineRepository.SavedRoutine a,
                                                  @NonNull RoutineRepository.SavedRoutine b) {
                    return Objects.equals(a, b);
                }
            };
}
