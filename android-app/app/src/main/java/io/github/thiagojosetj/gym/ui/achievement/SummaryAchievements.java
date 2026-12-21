package io.github.thiagojosetj.gym.ui.achievement;

import android.animation.ValueAnimator;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;
import androidx.fragment.app.Fragment;
import androidx.lifecycle.LiveData;
import androidx.lifecycle.Observer;
import java.util.ArrayList;
import java.util.List;
import io.github.thiagojosetj.gym.R;
import io.github.thiagojosetj.gym.data.repository.AchievementRepository;
import io.github.thiagojosetj.gym.ui.common.ViewModelFactories;

/** A quiet addition to the completed workout summary. */
public final class SummaryAchievements {
    private SummaryAchievements() {}

    public static Runnable bind(Fragment fragment, LinearLayout container, String sessionId) {
        LiveData<List<AchievementRepository.Card>> source =
                ViewModelFactories.container(fragment).achievements.observeEarned();
        boolean[] announced = {false};
        Observer<List<AchievementRepository.Card>> observer = cards -> {
            container.removeAllViews();
            if (cards == null) return;
            for (AchievementRepository.Card card : cards) {
                List<String> levels = levelsFor(card, sessionId);
                if (!levels.isEmpty()) {
                    TextView label = new TextView(fragment.requireContext());
                    label.setText(fragment.getString(R.string.achievement_earned,
                            fragment.getString(R.string.achievement_earned_level, card.name(), String.join(", ", levels))));
                    label.setCompoundDrawablesWithIntrinsicBounds(R.drawable.ic_achievement, 0, 0, 0);
                    label.setPadding(0, 8, 0, 8);
                    container.addView(label);
                    if (!announced[0] && ValueAnimator.areAnimatorsEnabled()) {
                        label.setAlpha(0.5f);
                        label.animate().alpha(1f).setDuration(250).start();
                    }
                    announced[0] = true;
                }
            }
        };
        source.observe(fragment.getViewLifecycleOwner(), observer);
        return () -> source.removeObserver(observer);
    }

    public static List<String> levelsFor(AchievementRepository.Card card, String sessionId) {
        List<String> levels = new ArrayList<>();
        for (AchievementRepository.Level level : card.levels()) {
            if (level.unlockedAt() != null && sessionId.equals(level.sessionId())) levels.add(level.name());
        }
        return levels;
    }
}
