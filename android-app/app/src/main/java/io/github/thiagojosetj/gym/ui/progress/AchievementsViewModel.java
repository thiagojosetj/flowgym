package io.github.thiagojosetj.gym.ui.progress;

import androidx.annotation.Nullable;
import androidx.lifecycle.LiveData;
import androidx.lifecycle.MediatorLiveData;
import androidx.lifecycle.MutableLiveData;
import androidx.lifecycle.ViewModel;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import io.github.thiagojosetj.gym.data.repository.AchievementRepository;
import io.github.thiagojosetj.gym.data.repository.SettingsRepository;
import io.github.thiagojosetj.gym.domain.achievement.AchievementCategory;
import io.github.thiagojosetj.gym.domain.achievement.AchievementProgress;
import io.github.thiagojosetj.gym.domain.model.WeightUnit;
import io.github.thiagojosetj.gym.domain.settings.AppSettings;

/**
 * State and category filter for {@link AchievementsFragment} (PRODUCT_SPEC §13).
 */
public final class AchievementsViewModel extends ViewModel {

    public record State(
            boolean loading,
            int unlockedTierCount,
            int totalTierCount,
            @Nullable AchievementCategory selectedCategory,
            List<AchievementProgress> items,
            WeightUnit weightUnit) {

        static final State LOADING = new State(
                true, 0, 0, null, Collections.emptyList(), WeightUnit.KILOGRAM);
    }

    private final MutableLiveData<AchievementCategory> filter = new MutableLiveData<>(null);
    private final MediatorLiveData<State> state = new MediatorLiveData<>(State.LOADING);

    private @Nullable List<AchievementProgress> latestAll;
    private WeightUnit latestUnit = WeightUnit.KILOGRAM;

    public AchievementsViewModel(AchievementRepository achievements, SettingsRepository settings) {
        LiveData<List<AchievementProgress>> progressSource = achievements.observeProgress();
        LiveData<AppSettings> settingsSource = settings.observeSettings();

        state.addSource(progressSource, next -> {
            latestAll = next;
            publish();
        });
        state.addSource(settingsSource, appSettings -> {
            if (appSettings != null && appSettings.weightUnit() != null) {
                latestUnit = appSettings.weightUnit();
                publish();
            }
        });
        state.addSource(filter, ignored -> publish());
    }

    public LiveData<State> state() {
        return state;
    }

    public void selectCategory(@Nullable AchievementCategory category) {
        filter.setValue(category);
    }

    private void publish() {
        if (latestAll == null) {
            return;
        }
        AchievementCategory activeFilter = filter.getValue();
        int unlockedTiers = 0;
        int totalTiers = 0;
        List<AchievementProgress> visible = new ArrayList<>(latestAll.size());
        for (AchievementProgress item : latestAll) {
            unlockedTiers += item.unlockedTiers().size();
            totalTiers += item.definition().tiers().size();
            if (activeFilter == null || item.definition().category() == activeFilter) {
                visible.add(item);
            }
        }
        state.setValue(new State(
                false,
                unlockedTiers,
                totalTiers,
                activeFilter,
                Collections.unmodifiableList(visible),
                latestUnit));
    }
}
