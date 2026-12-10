package io.github.thiagojosetj.gym.ui.progress;

import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.widget.PopupMenu;
import androidx.fragment.app.Fragment;
import androidx.lifecycle.ViewModelProvider;

import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.snackbar.Snackbar;

import java.text.NumberFormat;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.time.format.FormatStyle;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import io.github.thiagojosetj.gym.AppContainer;
import io.github.thiagojosetj.gym.R;
import io.github.thiagojosetj.gym.databinding.FragmentBodyWeightBinding;
import io.github.thiagojosetj.gym.databinding.ItemBodyWeightEntryBinding;
import io.github.thiagojosetj.gym.domain.body.BioimpedanceMetric;
import io.github.thiagojosetj.gym.domain.body.BodyChartMetric;
import io.github.thiagojosetj.gym.domain.body.BodyMetricSeries;
import io.github.thiagojosetj.gym.domain.body.BodyWeightDelta;
import io.github.thiagojosetj.gym.domain.body.BodyWeightEntry;
import io.github.thiagojosetj.gym.domain.body.BodyWeightHistory;
import io.github.thiagojosetj.gym.domain.model.WeightUnit;
import io.github.thiagojosetj.gym.domain.progress.ProgressWindow;
import io.github.thiagojosetj.gym.ui.common.NumberInput;
import io.github.thiagojosetj.gym.ui.common.ViewModelFactories;

/**
 * Body weight tracking and trend chart (PRODUCT_SPEC PRG-05).
 *
 * <p>Reuses {@link SessionChartView} (ADR-0042) with no new dependencies. Never invents a change
 * from zero on the first measurement and never draws a trend line for a single point.
 */
public class BodyWeightFragment extends Fragment {

    private static final String ENTRY_SHEET_TAG = "body_weight_entry_sheet";
    private static final float DISABLED_ALPHA = 0.38f;

    private FragmentBodyWeightBinding binding;
    private BodyWeightViewModel viewModel;
    private boolean applyingState;
    @Nullable
    private AlertDialog deleteDialog;

    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container,
                             @Nullable Bundle savedInstanceState) {
        binding = FragmentBodyWeightBinding.inflate(inflater, container, false);
        return binding.getRoot();
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        AppContainer app = ViewModelFactories.container(this);
        viewModel = new ViewModelProvider(this, ViewModelFactories.of(BodyWeightViewModel.class,
                () -> new BodyWeightViewModel(app.bodyMeasurements, app.settings, app.clock, app.zone)))
                .get(BodyWeightViewModel.class);

        binding.buttonRecordFirst.setOnClickListener(v -> openNewEntrySheet());
        binding.fabAddWeight.setOnClickListener(v -> openNewEntrySheet());
        binding.windowGroup.addOnButtonCheckedListener((group, checkedId, isChecked) -> {
            if (applyingState || !isChecked) {
                return;
            }
            viewModel.show(windowOf(checkedId));
        });
        binding.chartMetricChips.setOnCheckedStateChangeListener((group, checkedIds) -> {
            if (applyingState || checkedIds.isEmpty()) {
                return;
            }
            viewModel.selectMetric(metricOfChip(checkedIds.get(0)));
        });
        binding.chart.setOnPointSelectedListener(this::readOut);

        viewModel.state().observe(getViewLifecycleOwner(), this::render);
        viewModel.messages().observe(getViewLifecycleOwner(), event -> {
            BodyWeightViewModel.Message message = event.consume();
            if (message == null || binding == null) {
                return;
            }
            int textId = switch (message) {
                case SAVED -> R.string.body_weight_saved;
                case UPDATED -> R.string.body_weight_updated;
                case DELETED -> R.string.body_weight_deleted;
                case FAILED -> R.string.body_weight_operation_failed;
            };
            Snackbar.make(binding.getRoot(), textId, Snackbar.LENGTH_SHORT).show();
        });
    }

    private void render(BodyWeightViewModel.State state) {
        BodyWeightHistory history = state.history();
        boolean empty = history.isEmpty();
        binding.emptyState.setVisibility(empty ? View.VISIBLE : View.GONE);
        binding.content.setVisibility(empty ? View.GONE : View.VISIBLE);
        if (empty) {
            binding.entriesList.removeAllViews();
            return;
        }
        WeightUnit unit = state.weightUnit();
        renderSummary(history, state.shown().size(), unit);
        renderWindow(state.window(), history.size(), state.shown().size());
        renderChartMetrics(state.availableMetrics(), state.selectedMetric());
        renderChart(state.chartSeries(), unit);
        renderEntries(state.shown(), unit);
    }

    private void renderSummary(BodyWeightHistory history, int shownCount, WeightUnit unit) {
        BodyWeightEntry latest = history.latest();
        if (latest == null) {
            return;
        }
        binding.latestWeight.setText(loadText(latest.weightGrams(), unit));
        binding.latestDate.setText(spokenDayOf(latest.localDate()));

        BodyWeightDelta delta = history.latestDelta();
        BodyWeightEntry previous = history.previous();
        if (delta == null || previous == null) {
            // First measurement is a baseline, never a gain from zero.
            binding.latestDelta.setText(R.string.body_weight_baseline);
        } else {
            String previousDate = spokenDayOf(previous.localDate());
            String formattedDelta = loadText(Math.abs(delta.deltaGrams()), unit);
            switch (delta.direction()) {
                case UP -> binding.latestDelta.setText(
                        getString(R.string.body_weight_delta_up, formattedDelta, previousDate));
                case DOWN -> binding.latestDelta.setText(
                        getString(R.string.body_weight_delta_down, formattedDelta, previousDate));
                case UNCHANGED -> binding.latestDelta.setText(
                        getString(R.string.body_weight_delta_same, previousDate));
            }
        }
        String latestBio = formatBioimpedanceSummary(latest, unit);
        binding.latestBioimpedance.setVisibility(latestBio == null ? View.GONE : View.VISIBLE);
        binding.latestBioimpedance.setText(latestBio);
        binding.summaryScopeNote.setVisibility(
                shownCount < history.size() ? View.VISIBLE : View.GONE);
    }

    private void renderWindow(ProgressWindow window, int total, int shown) {
        applyingState = true;
        for (ProgressWindow option : ProgressWindow.values()) {
            View button = binding.getRoot().findViewById(idOf(option));
            if (option != ProgressWindow.ALL) {
                ((android.widget.Button) button).setText(numberOf(option.size()));
                button.setContentDescription(getResources().getQuantityString(
                        R.plurals.body_weight_window_last, option.size(), option.size()));
            } else {
                button.setContentDescription(getString(R.string.body_weight_window_all_spoken));
            }
            boolean usable = option == ProgressWindow.ALL || option.narrows(total);
            button.setEnabled(usable);
            button.setAlpha(usable ? 1f : DISABLED_ALPHA);
        }
        binding.windowGroup.check(idOf(window));
        applyingState = false;

        boolean narrowed = shown < total;
        binding.windowNote.setVisibility(narrowed ? View.VISIBLE : View.GONE);
        if (narrowed) {
            binding.windowNote.setText(getResources().getQuantityString(
                    R.plurals.body_weight_showing, total, shown, total));
        }
    }

    private void renderChartMetrics(List<BodyChartMetric> available, BodyChartMetric selected) {
        boolean showStrip = available.size() > 1;
        binding.chartMetricScroll.setVisibility(showStrip ? View.VISIBLE : View.GONE);
        if (!showStrip) {
            return;
        }
        applyingState = true;
        for (BodyChartMetric metric : BodyChartMetric.values()) {
            View chip = binding.getRoot().findViewById(chipIdOf(metric));
            chip.setVisibility(available.contains(metric) ? View.VISIBLE : View.GONE);
        }
        binding.chartMetricChips.check(chipIdOf(selected));
        applyingState = false;
    }

    private void renderChart(BodyMetricSeries series, WeightUnit unit) {
        boolean hasTrend = series.hasTrend();
        binding.chartCard.setVisibility(hasTrend ? View.VISIBLE : View.GONE);
        binding.chartNote.setVisibility(hasTrend ? View.GONE : View.VISIBLE);
        if (!hasTrend) {
            binding.chartOmittedNote.setVisibility(View.GONE);
            if (series.metric() == BodyChartMetric.BODY_WEIGHT) {
                binding.chartNote.setText(R.string.body_weight_chart_needs_two);
            } else if (series.isEmpty()) {
                binding.chartNote.setText(getString(
                        R.string.body_bio_chart_empty_in_window, metricLabel(series.metric())));
            } else {
                binding.chartNote.setText(getString(
                        R.string.body_bio_chart_needs_two, metricLabel(series.metric())));
            }
            return;
        }
        List<BodyMetricSeries.Point> points = series.points();
        List<SessionChartView.Point> plotted = new ArrayList<>(points.size());
        for (BodyMetricSeries.Point point : points) {
            plotted.add(new SessionChartView.Point(
                    point.plotValue(), shortDayOf(point.localDate()), false));
        }
        binding.chartCaption.setText(chartCaption(series.metric(), unit));
        binding.chart.setPoints(plotted, value -> formatPlotValue(series.metric(), value, unit));
        binding.chart.setContentDescription(spokenChart(series, unit));
        int omitted = series.omittedWithoutMetric();
        if (omitted > 0) {
            binding.chartOmittedNote.setVisibility(View.VISIBLE);
            binding.chartOmittedNote.setText(getResources().getQuantityString(
                    R.plurals.body_bio_chart_omitted, omitted, omitted, metricLabel(series.metric())));
        } else {
            binding.chartOmittedNote.setVisibility(View.GONE);
        }
        readOut(binding.chart.selectedIndex());
    }

    private void readOut(int index) {
        BodyWeightViewModel.State state = viewModel.state().getValue();
        if (state == null || state.chartSeries() == null) {
            return;
        }
        List<BodyMetricSeries.Point> points = state.chartSeries().points();
        if (index < 0 || index >= points.size()) {
            return;
        }
        BodyMetricSeries.Point point = points.get(index);
        binding.chartReading.setText(getString(R.string.body_weight_chart_reading,
                shortDayOf(point.localDate()),
                formatPlotValue(state.chartSeries().metric(), point.plotValue(), state.weightUnit())));
    }

    private void renderEntries(List<BodyWeightEntry> entries, WeightUnit unit) {
        binding.entriesList.removeAllViews();
        LayoutInflater inflater = LayoutInflater.from(requireContext());
        for (int i = entries.size() - 1; i >= 0; i--) {
            BodyWeightEntry entry = entries.get(i);
            ItemBodyWeightEntryBinding row =
                    ItemBodyWeightEntryBinding.inflate(inflater, binding.entriesList, false);
            String weightText = loadText(entry.weightGrams(), unit);
            String dateText = spokenDayOf(entry.localDate());
            row.entryWeight.setText(weightText);
            row.entryDate.setText(dateText);
            String bioText = formatBioimpedanceSummary(entry, unit);
            row.entryBioimpedance.setVisibility(bioText == null ? View.GONE : View.VISIBLE);
            row.entryBioimpedance.setText(bioText);
            boolean hasNotes = entry.notes() != null;
            row.entryNotes.setVisibility(hasNotes ? View.VISIBLE : View.GONE);
            row.entryNotes.setText(entry.notes());
            row.buttonMore.setContentDescription(
                    getString(R.string.body_weight_more_options, dateText));
            row.buttonMore.setOnClickListener(v -> showEntryMenu(entry, weightText, dateText, v));
            binding.entriesList.addView(row.getRoot());
        }
    }

    @Nullable
    private String formatBioimpedanceSummary(BodyWeightEntry entry, WeightUnit unit) {
        if (!entry.hasBioimpedance()) {
            return null;
        }
        Map<BioimpedanceMetric, Double> bio = entry.bioimpedance();
        Locale locale = locale();
        List<String> parts = new ArrayList<>(bio.size());
        for (BioimpedanceMetric metric : BioimpedanceMetric.values()) {
            Double value = bio.get(metric);
            if (value == null) {
                continue;
            }
            String label = getString(bioLabelRes(metric));
            if (metric.isMassInGrams()) {
                parts.add(getString(R.string.body_bio_item_mass,
                        label, loadText(Math.round(value), unit)));
            } else if ("%".equals(metric.storageUnit())) {
                parts.add(getString(R.string.body_bio_item_pct,
                        label, NumberInput.formatDecimal(value, locale)));
            } else {
                parts.add(getString(R.string.body_bio_item_level,
                        label, NumberInput.formatDecimal(value, locale)));
            }
        }
        return parts.isEmpty() ? null : String.join(getString(R.string.separator_dot), parts);
    }

    private static int bioLabelRes(BioimpedanceMetric metric) {
        return switch (metric) {
            case BODY_FAT_PERCENT -> R.string.body_bio_fat_pct;
            case MUSCLE_MASS_GRAMS -> R.string.body_bio_muscle_mass;
            case LEAN_MASS_GRAMS -> R.string.body_bio_lean_mass;
            case FAT_MASS_GRAMS -> R.string.body_bio_fat_mass;
            case WATER_PERCENT -> R.string.body_bio_water_pct;
            case VISCERAL_FAT -> R.string.body_bio_visceral_fat;
        };
    }

    private void showEntryMenu(BodyWeightEntry entry, String weightText, String dateText, View anchor) {
        PopupMenu popup = new PopupMenu(requireContext(), anchor);
        popup.inflate(R.menu.menu_body_weight_entry);
        popup.setOnMenuItemClickListener(item -> {
            int id = item.getItemId();
            if (id == R.id.action_edit) {
                openEditEntrySheet(entry.id());
                return true;
            }
            if (id == R.id.action_delete) {
                confirmDelete(entry.id(), weightText, dateText);
                return true;
            }
            return false;
        });
        popup.show();
    }

    private void confirmDelete(String entryId, String weightText, String dateText) {
        deleteDialog = new MaterialAlertDialogBuilder(requireContext())
                .setTitle(R.string.body_weight_delete_title)
                .setMessage(getString(R.string.body_weight_delete_message, weightText, dateText))
                .setNegativeButton(R.string.action_cancel, null)
                .setPositiveButton(R.string.action_delete, (d, which) -> viewModel.delete(entryId))
                .show();
    }

    private void openNewEntrySheet() {
        if (getChildFragmentManager().findFragmentByTag(ENTRY_SHEET_TAG) == null) {
            BodyWeightEntrySheet.newInstance().show(getChildFragmentManager(), ENTRY_SHEET_TAG);
        }
    }

    private void openEditEntrySheet(String entryId) {
        if (getChildFragmentManager().findFragmentByTag(ENTRY_SHEET_TAG) == null) {
            BodyWeightEntrySheet.forEdit(entryId).show(getChildFragmentManager(), ENTRY_SHEET_TAG);
        }
    }

    private String chartCaption(BodyChartMetric metric, WeightUnit unit) {
        if (metric == BodyChartMetric.BODY_WEIGHT) {
            return getString(R.string.body_weight_chart_caption, unit.symbol());
        }
        if (metric.isMassInGrams()) {
            return getString(R.string.body_bio_chart_caption_mass, metricLabel(metric), unit.symbol());
        }
        return metricLabel(metric);
    }

    private String metricLabel(BodyChartMetric metric) {
        if (metric == BodyChartMetric.BODY_WEIGHT) {
            return getString(R.string.body_weight_title);
        }
        return getString(bioLabelRes(metric.bioimpedanceMetric()));
    }

    private String formatPlotValue(BodyChartMetric metric, long plotValue, WeightUnit unit) {
        if (metric.isMassInGrams()) {
            return loadText(plotValue, unit);
        }
        String formatted = NumberInput.formatDecimal(metric.fromPlotValue(plotValue), locale());
        if (metric.isPercent()) {
            return formatted + "%";
        }
        return formatted;
    }

    private String spokenChart(BodyMetricSeries series, WeightUnit unit) {
        List<BodyMetricSeries.Point> points = series.points();
        String firstDate = spokenDayOf(points.get(0).localDate());
        String lastDate = spokenDayOf(points.get(points.size() - 1).localDate());
        String minText = formatPlotValue(series.metric(), series.minPlotValue(), unit);
        String maxText = formatPlotValue(series.metric(), series.maxPlotValue(), unit);
        if (series.metric() == BodyChartMetric.BODY_WEIGHT) {
            return getResources().getQuantityString(R.plurals.body_weight_chart_spoken, points.size(),
                    points.size(), firstDate, lastDate, minText, maxText);
        }
        return getResources().getQuantityString(R.plurals.body_bio_chart_spoken, points.size(),
                metricLabel(series.metric()), points.size(), firstDate, lastDate, minText, maxText);
    }

    private String loadText(long grams, WeightUnit unit) {
        return getString(R.string.session_weight_value,
                NumberInput.formatDecimal(unit.fromGrams(grams), locale()), unit.symbol());
    }

    private String shortDayOf(LocalDate date) {
        return DateTimeFormatter.ofPattern("d MMM", locale()).format(date);
    }

    private String spokenDayOf(LocalDate date) {
        return DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM)
                .withLocale(locale())
                .format(date);
    }

    private String numberOf(int value) {
        return NumberFormat.getIntegerInstance(locale()).format(value);
    }

    private Locale locale() {
        return getResources().getConfiguration().getLocales().get(0);
    }

    private static int chipIdOf(BodyChartMetric metric) {
        return switch (metric) {
            case BODY_WEIGHT -> R.id.chip_metric_weight;
            case BODY_FAT_PERCENT -> R.id.chip_metric_body_fat;
            case MUSCLE_MASS_GRAMS -> R.id.chip_metric_muscle_mass;
            case LEAN_MASS_GRAMS -> R.id.chip_metric_lean_mass;
            case FAT_MASS_GRAMS -> R.id.chip_metric_fat_mass;
            case WATER_PERCENT -> R.id.chip_metric_water;
            case VISCERAL_FAT -> R.id.chip_metric_visceral_fat;
        };
    }

    private static BodyChartMetric metricOfChip(int chipId) {
        if (chipId == R.id.chip_metric_body_fat) {
            return BodyChartMetric.BODY_FAT_PERCENT;
        }
        if (chipId == R.id.chip_metric_muscle_mass) {
            return BodyChartMetric.MUSCLE_MASS_GRAMS;
        }
        if (chipId == R.id.chip_metric_lean_mass) {
            return BodyChartMetric.LEAN_MASS_GRAMS;
        }
        if (chipId == R.id.chip_metric_fat_mass) {
            return BodyChartMetric.FAT_MASS_GRAMS;
        }
        if (chipId == R.id.chip_metric_water) {
            return BodyChartMetric.WATER_PERCENT;
        }
        if (chipId == R.id.chip_metric_visceral_fat) {
            return BodyChartMetric.VISCERAL_FAT;
        }
        return BodyChartMetric.BODY_WEIGHT;
    }

    private static int idOf(ProgressWindow window) {
        return switch (window) {
            case LAST_5 -> R.id.window_5;
            case LAST_10 -> R.id.window_10;
            case LAST_30 -> R.id.window_30;
            case ALL -> R.id.window_all;
        };
    }

    private static ProgressWindow windowOf(int buttonId) {
        if (buttonId == R.id.window_5) {
            return ProgressWindow.LAST_5;
        }
        if (buttonId == R.id.window_10) {
            return ProgressWindow.LAST_10;
        }
        if (buttonId == R.id.window_30) {
            return ProgressWindow.LAST_30;
        }
        return ProgressWindow.ALL;
    }

    @Override
    public void onDestroyView() {
        super.onDestroyView();
        if (deleteDialog != null) {
            deleteDialog.dismiss();
            deleteDialog = null;
        }
        binding = null;
    }
}
