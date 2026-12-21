package io.github.thiagojosetj.gym.ui.achievement;

import androidx.lifecycle.LiveData;
import androidx.lifecycle.ViewModel;
import java.util.List;
import io.github.thiagojosetj.gym.data.repository.AchievementRepository;
import io.github.thiagojosetj.gym.data.repository.SettingsRepository;
import io.github.thiagojosetj.gym.domain.model.WeightUnit;
import androidx.lifecycle.Transformations;

public final class AchievementsViewModel extends ViewModel {
    public final LiveData<List<AchievementRepository.Card>> cards;
    public final LiveData<WeightUnit> unit;

    public AchievementsViewModel(AchievementRepository achievements, SettingsRepository settings) {
        cards = achievements.observe();
        unit = Transformations.map(settings.observeSettings(), s -> s.weightUnit());
    }
}
