package io.github.thiagojosetj.gym.ui.progress;

import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;
import androidx.lifecycle.ViewModelProvider;

import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.snackbar.Snackbar;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.time.format.FormatStyle;
import java.text.DecimalFormat;
import java.text.DecimalFormatSymbols;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import io.github.thiagojosetj.gym.AppContainer;
import io.github.thiagojosetj.gym.R;
import io.github.thiagojosetj.gym.databinding.FragmentBodyWeightBinding;
import io.github.thiagojosetj.gym.databinding.ItemBodyWeightBinding;
import io.github.thiagojosetj.gym.data.repository.BodyWeightRepository;
import io.github.thiagojosetj.gym.domain.model.WeightUnit;
import io.github.thiagojosetj.gym.domain.progress.BodyWeightEntry;
import io.github.thiagojosetj.gym.ui.common.ViewModelFactories;

/** Body measurements, separate from workout loads and their volume. */
public class BodyWeightFragment extends Fragment {
    private FragmentBodyWeightBinding binding;
    private BodyWeightViewModel model;
    private WeightUnit inputUnit;
    private BodyWeightRepository.History history;
    private boolean saving;

    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container,
                             @Nullable Bundle state) {
        binding = FragmentBodyWeightBinding.inflate(inflater, container, false);
        return binding.getRoot();
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle state) {
        AppContainer app = ViewModelFactories.container(this);
        model = new ViewModelProvider(this, ViewModelFactories.of(BodyWeightViewModel.class,
                () -> new BodyWeightViewModel(app.bodyWeights, app.settings)))
                .get(BodyWeightViewModel.class);
        binding.saveWeight.setOnClickListener(v -> {
            String input = binding.weightInput.getText() == null ? ""
                    : binding.weightInput.getText().toString();
            if (!model.add(input, inputUnit)) {
                binding.weightField.setError(getString(R.string.body_weight_invalid));
            }
        });
        model.unit().observe(getViewLifecycleOwner(), unit -> {
            if (unit == null) return;
            if (inputUnit != null && inputUnit != unit) {
                // A typed number belongs to the unit shown when it was entered.
                binding.weightInput.setText("");
            }
            inputUnit = unit;
            binding.weightField.setHint(getString(R.string.body_weight_input, unit.symbol()));
            updateEnabled();
            render();
        });
        model.entries().observe(getViewLifecycleOwner(), value -> {
            history = value;
            render();
        });
        model.saving().observe(getViewLifecycleOwner(), busy -> {
            saving = Boolean.TRUE.equals(busy);
            updateEnabled();
        });
        model.result().observe(getViewLifecycleOwner(), result -> {
            if (result == null) return;
            if (result.success() && result.operation() == BodyWeightViewModel.Operation.ADD) {
                binding.weightInput.setText("");
                binding.weightField.setError(null);
            } else if (!result.success()) {
                Snackbar.make(binding.getRoot(), result.operation() == BodyWeightViewModel.Operation.ADD
                        ? R.string.body_weight_error : R.string.body_weight_delete_error,
                        Snackbar.LENGTH_LONG).show();
            }
            model.consumeResult();
        });
    }

    private void render() {
        if (binding == null || inputUnit == null || history == null) return;
        List<BodyWeightEntry> entries = history.entries();
        binding.weightRows.removeAllViews();
        binding.weightInvalid.setVisibility(history.invalidCount() > 0 ? View.VISIBLE : View.GONE);
        binding.weightInvalid.setText(getString(R.string.body_weight_invalid_count, history.invalidCount()));
        boolean empty = entries.isEmpty();
        binding.weightEmpty.setVisibility(empty ? View.VISIBLE : View.GONE);
        binding.weightChart.setVisibility(entries.size() >= 2 ? View.VISIBLE : View.GONE);
        binding.weightChartNote.setVisibility(entries.size() < 2 ? View.VISIBLE : View.GONE);
        List<SessionChartView.Point> points = new ArrayList<>();
        for (BodyWeightEntry entry : entries) {
            points.add(new SessionChartView.Point(entry.weight().grams(), shortDay(entry), false));
        }
        binding.weightChart.setPoints(points, this::weightText);
        binding.weightChart.setContentDescription(getString(R.string.body_weight_chart_description));
        // Newest first in the text list, chronological order in the chart.
        LayoutInflater inflater = LayoutInflater.from(requireContext());
        for (int i = entries.size() - 1; i >= 0; i--) {
            BodyWeightEntry entry = entries.get(i);
            ItemBodyWeightBinding row = ItemBodyWeightBinding.inflate(inflater, binding.weightRows, false);
            String description = getString(R.string.body_weight_row, dateTime(entry),
                    weightText(entry.weight().grams()));
            if (!entry.standalone()) {
                row.weightReading.setText(getString(R.string.composition_weight_source, description));
                row.deleteWeight.setVisibility(View.GONE);
                binding.weightRows.addView(row.getRoot());
                continue;
            }
            row.weightReading.setText(description);
            row.deleteWeight.setContentDescription(getString(R.string.body_weight_delete_description,
                    description));
            row.deleteWeight.setOnClickListener(v -> new MaterialAlertDialogBuilder(requireContext())
                    .setTitle(R.string.body_weight_delete_title)
                    .setMessage(getString(R.string.body_weight_delete_message, description))
                    .setNegativeButton(android.R.string.cancel, null)
                    .setPositiveButton(R.string.action_delete, (dialog, which) -> model.delete(entry.id()))
                    .show());
            binding.weightRows.addView(row.getRoot());
        }
        updateEnabled();
    }

    private void updateEnabled() {
        if (binding == null) return;
        binding.weightInput.setEnabled(!saving);
        binding.saveWeight.setEnabled(!saving && inputUnit != null);
        for (int i = 0; i < binding.weightRows.getChildCount(); i++) {
            binding.weightRows.getChildAt(i).findViewById(R.id.delete_weight).setEnabled(!saving);
        }
    }

    private String weightText(long grams) {
        return getString(R.string.session_weight_value,
                new DecimalFormat("0.###", DecimalFormatSymbols.getInstance(locale()))
                        .format(inputUnit.fromGrams(grams)), inputUnit.symbol());
    }

    private String shortDay(BodyWeightEntry entry) {
        try {
            return LocalDate.parse(entry.localDate()).format(DateTimeFormatter.ofPattern("d MMM", locale()));
        } catch (java.time.format.DateTimeParseException e) {
            return entry.localDate();
        }
    }

    private String dateTime(BodyWeightEntry entry) {
        String day;
        try {
            day = LocalDate.parse(entry.localDate()).format(
                    DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM).withLocale(locale()));
        } catch (java.time.format.DateTimeParseException e) {
            day = entry.localDate();
        }
        String time = Instant.ofEpochMilli(entry.measuredAt()).atZone(ZoneOffset.ofTotalSeconds(entry.offsetSeconds()))
                .format(DateTimeFormatter.ofLocalizedTime(FormatStyle.SHORT).withLocale(locale()));
        return getString(R.string.body_weight_date_time, day, time);
    }

    private Locale locale() { return getResources().getConfiguration().getLocales().get(0); }

    @Override
    public void onDestroyView() {
        super.onDestroyView();
        binding = null;
    }
}
