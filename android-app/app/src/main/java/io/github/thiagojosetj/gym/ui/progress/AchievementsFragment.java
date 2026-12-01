package io.github.thiagojosetj.gym.ui.progress;

import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;
import androidx.lifecycle.ViewModelProvider;

import io.github.thiagojosetj.gym.AppContainer;
import io.github.thiagojosetj.gym.R;
import io.github.thiagojosetj.gym.databinding.FragmentAchievementsBinding;
import io.github.thiagojosetj.gym.domain.achievement.AchievementCategory;
import io.github.thiagojosetj.gym.ui.common.ViewModelFactories;

/**
 * Progressive achievements catalog and unlock tracker (PRODUCT_SPEC §13).
 */
public class AchievementsFragment extends Fragment {

    private FragmentAchievementsBinding binding;
    private AchievementsViewModel viewModel;
    private AchievementAdapter adapter;

    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container,
                             @Nullable Bundle savedInstanceState) {
        binding = FragmentAchievementsBinding.inflate(inflater, container, false);
        return binding.getRoot();
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        AppContainer app = ViewModelFactories.container(this);
        viewModel = new ViewModelProvider(this, ViewModelFactories.of(
                AchievementsViewModel.class,
                () -> new AchievementsViewModel(app.achievements, app.settings)))
                .get(AchievementsViewModel.class);

        adapter = new AchievementAdapter(app.executors.diskIO());
        binding.list.setAdapter(adapter);
        binding.list.setItemAnimator(null);

        binding.categoryChips.setOnCheckedStateChangeListener((group, checkedIds) -> {
            int checkedId = checkedIds.isEmpty() ? R.id.chip_all : checkedIds.get(0);
            viewModel.selectCategory(categoryOf(checkedId));
        });

        viewModel.state().observe(getViewLifecycleOwner(), this::render);
    }

    private void render(AchievementsViewModel.State state) {
        if (state.loading()) {
            return;
        }
        binding.summaryCount.setText(getString(
                R.string.achievements_summary_count,
                state.unlockedTierCount(),
                state.totalTierCount()));
        adapter.setWeightUnit(state.weightUnit());
        adapter.submitList(state.items());
        boolean empty = state.items().isEmpty();
        binding.emptyState.setVisibility(empty ? View.VISIBLE : View.GONE);
        binding.list.setVisibility(empty ? View.GONE : View.VISIBLE);
    }

    @Nullable
    private static AchievementCategory categoryOf(int checkedId) {
        if (checkedId == R.id.chip_strength) {
            return AchievementCategory.STRENGTH;
        }
        if (checkedId == R.id.chip_consistency) {
            return AchievementCategory.CONSISTENCY;
        }
        if (checkedId == R.id.chip_adherence) {
            return AchievementCategory.ADHERENCE;
        }
        if (checkedId == R.id.chip_volume) {
            return AchievementCategory.VOLUME;
        }
        if (checkedId == R.id.chip_experience) {
            return AchievementCategory.EXPERIENCE;
        }
        if (checkedId == R.id.chip_records) {
            return AchievementCategory.RECORDS;
        }
        return null;
    }

    @Override
    public void onDestroyView() {
        super.onDestroyView();
        binding = null;
    }
}
