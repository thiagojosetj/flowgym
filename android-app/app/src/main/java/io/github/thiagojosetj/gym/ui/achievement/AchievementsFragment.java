package io.github.thiagojosetj.gym.ui.achievement;

import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;
import androidx.lifecycle.ViewModelProvider;
import com.google.android.material.card.MaterialCardView;
import java.text.DecimalFormat;
import java.text.DecimalFormatSymbols;
import java.util.List;
import java.util.Locale;
import io.github.thiagojosetj.gym.AppContainer;
import io.github.thiagojosetj.gym.R;
import io.github.thiagojosetj.gym.data.repository.AchievementRepository;
import io.github.thiagojosetj.gym.databinding.FragmentAchievementsBinding;
import io.github.thiagojosetj.gym.domain.model.WeightUnit;
import io.github.thiagojosetj.gym.ui.common.ViewModelFactories;

public class AchievementsFragment extends Fragment {
    private FragmentAchievementsBinding binding;
    private List<AchievementRepository.Card> cards;
    private WeightUnit unit;

    @Override public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container,
                                       @Nullable Bundle state) {
        binding = FragmentAchievementsBinding.inflate(inflater, container, false);
        return binding.getRoot();
    }

    @Override public void onViewCreated(@NonNull View view, @Nullable Bundle state) {
        AppContainer app = ViewModelFactories.container(this);
        AchievementsViewModel model = new ViewModelProvider(this, ViewModelFactories.of(
                AchievementsViewModel.class, () -> new AchievementsViewModel(app.achievements, app.settings)))
                .get(AchievementsViewModel.class);
        model.cards.observe(getViewLifecycleOwner(), value -> { cards = value; render(); });
        model.unit.observe(getViewLifecycleOwner(), value -> {
            unit = value;
            render();
        });
    }

    private int dp(int value) { return Math.round(value * getResources().getDisplayMetrics().density); }

    private int spacing(int attr, int fallbackDp) {
        android.util.TypedValue value = new android.util.TypedValue();
        if (!requireContext().getTheme().resolveAttribute(attr, value, true)) return dp(fallbackDp);
        return android.util.TypedValue.complexToDimensionPixelSize(value.data, getResources().getDisplayMetrics());
    }

    private void render() {
        if (binding == null || cards == null || unit == null) return;
        LinearLayout list = binding.achievementList;
        list.removeAllViews();
        if (cards.isEmpty()) {
            TextView empty = new TextView(requireContext());
            empty.setText(R.string.achievement_empty);
            list.addView(empty);
        }
        int margin = spacing(R.attr.gym_space_m, 12);
        int padding = spacing(R.attr.gym_space_l, 16);
        for (AchievementRepository.Card card : cards) {
            MaterialCardView surface = new MaterialCardView(requireContext());
            LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(-1, -2);
            params.bottomMargin = margin;
            list.addView(surface, params);
            LinearLayout body = new LinearLayout(requireContext());
            body.setOrientation(LinearLayout.VERTICAL);
            body.setPadding(padding, padding, padding, padding);
            surface.addView(body);
            LinearLayout heading = new LinearLayout(requireContext());
            heading.setGravity(android.view.Gravity.CENTER_VERTICAL);
            body.addView(heading);
            ImageView icon = new ImageView(requireContext());
            icon.setImageResource(R.drawable.ic_achievement);
            icon.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
            heading.addView(icon, new LinearLayout.LayoutParams(dp(32), dp(32)));
            TextView title = label(card.name());
            title.setTextAppearance(com.google.android.material.R.style.TextAppearance_Material3_TitleLarge);
            title.setAccessibilityHeading(true);
            title.setPadding(margin, 0, 0, 0);
            heading.addView(title);
            body.addView(label(card.description()));
            boolean grams = "VOLUME_G".equals(card.type()) || "MAX_LOAD_G".equals(card.type());
            body.addView(label(card.current() == null ? getString(R.string.achievement_unknown)
                    : getString(R.string.achievement_current, value(card.current(), grams))));
            for (AchievementRepository.Level level : card.levels()) {
                body.addView(label(getString(R.string.achievement_level, level.name(),
                        value(level.threshold(), grams), getString(level.unlockedAt() == null
                                ? R.string.achievement_locked : R.string.achievement_unlocked))));
                if (level.unlockedAt() != null && level.sessionDate() != null) {
                    String date = java.time.format.DateTimeFormatter.ofLocalizedDate(java.time.format.FormatStyle.MEDIUM)
                            .withLocale(getResources().getConfiguration().getLocales().get(0))
                            .format(java.time.LocalDate.parse(level.sessionDate()));
                    body.addView(label(getString(R.string.achievement_date, level.name(), date)));
                }
            }
        }
    }

    private TextView label(String text) {
        TextView label = new TextView(requireContext());
        label.setText(text);
        label.setPadding(0, spacing(R.attr.gym_space_xs, 4), 0, 0);
        return label;
    }

    private String value(long number, boolean grams) {
        if (!grams) return String.valueOf(number);
        Locale locale = getResources().getConfiguration().getLocales().get(0);
        String amount = new DecimalFormat("0.###", DecimalFormatSymbols.getInstance(locale))
                .format(unit.fromGrams(number));
        return getString(R.string.session_weight_value, amount, unit.symbol());
    }

    @Override public void onDestroyView() {
        super.onDestroyView();
        binding = null;
    }
}
