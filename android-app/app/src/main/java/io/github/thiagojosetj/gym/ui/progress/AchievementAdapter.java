package io.github.thiagojosetj.gym.ui.progress;

import android.content.Context;
import android.view.LayoutInflater;
import android.view.ViewGroup;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.DiffUtil;
import androidx.recyclerview.widget.ListAdapter;
import androidx.recyclerview.widget.RecyclerView;

import com.google.android.material.color.MaterialColors;

import java.text.NumberFormat;
import java.util.Locale;
import java.util.concurrent.Executor;

import io.github.thiagojosetj.gym.R;
import io.github.thiagojosetj.gym.databinding.ItemAchievementBinding;
import io.github.thiagojosetj.gym.domain.achievement.AchievementProgress;
import io.github.thiagojosetj.gym.domain.achievement.AchievementRuleType;
import io.github.thiagojosetj.gym.domain.achievement.AchievementTier;
import io.github.thiagojosetj.gym.domain.model.WeightUnit;
import io.github.thiagojosetj.gym.ui.common.ListDiffing;
import io.github.thiagojosetj.gym.ui.common.NumberInput;

/**
 * Renders progressive achievements cards with tier badges and current/next thresholds.
 */
final class AchievementAdapter extends ListAdapter<AchievementProgress, AchievementAdapter.Holder> {

    private WeightUnit unit = WeightUnit.KILOGRAM;

    AchievementAdapter(Executor diffExecutor) {
        super(ListDiffing.config(DIFF, diffExecutor));
    }

    void setWeightUnit(WeightUnit next) {
        if (next != null && next != unit) {
            unit = next;
            notifyItemRangeChanged(0, getItemCount());
        }
    }

    @NonNull
    @Override
    public Holder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        return new Holder(ItemAchievementBinding.inflate(
                LayoutInflater.from(parent.getContext()), parent, false));
    }

    @Override
    public void onBindViewHolder(@NonNull Holder holder, int position) {
        holder.bind(getItem(position), unit);
    }

    static final class Holder extends RecyclerView.ViewHolder {

        private final ItemAchievementBinding views;

        Holder(ItemAchievementBinding views) {
            super(views.getRoot());
            this.views = views;
        }

        void bind(AchievementProgress item, WeightUnit unit) {
            Context context = views.getRoot().getContext();
            Locale locale = context.getResources().getConfiguration().getLocales().get(0);

            views.title.setText(item.definition().name());
            views.description.setText(item.definition().description());

            AchievementTier highest = item.highestUnlockedTier();
            if (highest == null) {
                views.tierBadge.setText(R.string.achievements_tier_locked);
                views.tierBadge.setTextColor(MaterialColors.getColor(
                        views.tierBadge, com.google.android.material.R.attr.colorOnSurfaceVariant));
            } else {
                views.tierBadge.setText(highest.name());
                int colorAttr = highest.level() >= 3
                        ? com.google.android.material.R.attr.colorTertiary
                        : androidx.appcompat.R.attr.colorPrimary;
                views.tierBadge.setTextColor(MaterialColors.getColor(views.tierBadge, colorAttr));
            }

            views.progressBar.setProgress(item.progressPercent(), false);
            if (item.isCompleted()) {
                views.progressText.setText(R.string.achievements_completed);
            } else {
                AchievementTier next = item.nextTier();
                String currentText = formatValue(item.definition().ruleType(),
                        item.currentValue(), unit, locale);
                String targetText = formatValue(item.definition().ruleType(),
                        next == null ? item.currentValue() : next.threshold(), unit, locale);
                String nextName = next == null
                        ? context.getString(R.string.achievements_tier_locked)
                        : next.name();
                views.progressText.setText(context.getString(
                        R.string.achievements_next_goal, nextName, currentText, targetText));
            }
        }

        private static String formatValue(AchievementRuleType ruleType, long rawValue,
                                          WeightUnit unit, Locale locale) {
            return switch (ruleType) {
                case EXERCISE_MAX_WEIGHT_GRAMS -> NumberInput.formatDecimal(
                        unit.fromGrams(rawValue), locale) + " " + unit.symbol();
                case TOTAL_VOLUME_KG -> NumberInput.formatDecimal(
                        unit.fromGrams(rawValue * 1_000L), locale) + " " + unit.symbol();
                case TOTAL_SESSIONS, TOTAL_SETS_COMPLETED, CONSISTENCY_STREAK_DAYS,
                        ADHERENCE_STREAK_DAYS, TOTAL_PERSONAL_RECORDS ->
                        NumberFormat.getIntegerInstance(locale).format(rawValue);
            };
        }
    }

    private static final DiffUtil.ItemCallback<AchievementProgress> DIFF =
            new DiffUtil.ItemCallback<>() {
                @Override
                public boolean areItemsTheSame(@NonNull AchievementProgress a,
                                               @NonNull AchievementProgress b) {
                    return a.definition().id().equals(b.definition().id());
                }

                @Override
                public boolean areContentsTheSame(@NonNull AchievementProgress a,
                                                  @NonNull AchievementProgress b) {
                    return a.equals(b);
                }
            };
}
