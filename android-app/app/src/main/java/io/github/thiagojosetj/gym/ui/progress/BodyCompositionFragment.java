package io.github.thiagojosetj.gym.ui.progress;

import android.os.Bundle;
import android.view.*;
import android.widget.*;
import android.text.*;
import androidx.annotation.*;
import androidx.fragment.app.Fragment;
import androidx.lifecycle.ViewModelProvider;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.textfield.*;
import java.time.*;
import java.time.format.*;
import java.util.*;
import io.github.thiagojosetj.gym.*;
import io.github.thiagojosetj.gym.databinding.FragmentBodyCompositionBinding;
import io.github.thiagojosetj.gym.data.repository.BodyCompositionRepository;
import io.github.thiagojosetj.gym.domain.model.WeightUnit;
import io.github.thiagojosetj.gym.domain.progress.BodyCompositionMetric;
import io.github.thiagojosetj.gym.ui.common.ViewModelFactories;

public class BodyCompositionFragment extends Fragment {
    private FragmentBodyCompositionBinding binding;
    private BodyCompositionViewModel model;
    @Nullable private androidx.appcompat.app.AlertDialog dialog;
    private WeightUnit displayUnit;
    private BodyCompositionRepository.History history;
    private final Map<String,TextInputEditText> inputs = new LinkedHashMap<>();
    private Locale locale() { return getResources().getConfiguration().getLocales().get(0); }
    @Override public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup parent, @Nullable Bundle state) {
        binding = FragmentBodyCompositionBinding.inflate(inflater, parent, false);
        return binding.getRoot();
    }
    @Override public void onViewCreated(@NonNull View view, @Nullable Bundle state) {
        AppContainer app = ViewModelFactories.container(this);
        model = new ViewModelProvider(this, ViewModelFactories.of(BodyCompositionViewModel.class,
                () -> new BodyCompositionViewModel(app.bodyComposition, app.settings))).get(BodyCompositionViewModel.class);
        model.unit.observe(getViewLifecycleOwner(), unit -> {
            if (unit == null) return;
            displayUnit = unit;
            binding.compositionSave.setEnabled(!Boolean.TRUE.equals(model.busy.getValue()));
            if (model.draftUnit == null || model.draft.isEmpty()) model.draftUnit = unit;
            fields();
            render();
        });
        model.history.observe(getViewLifecycleOwner(), h -> { history = h; render(); });
        model.busy.observe(getViewLifecycleOwner(), busy -> {
            binding.compositionSave.setEnabled(!Boolean.TRUE.equals(busy) && displayUnit != null);
            for (TextInputEditText input : inputs.values()) input.setEnabled(!Boolean.TRUE.equals(busy));
            render();
        });
        model.result.observe(getViewLifecycleOwner(), success -> {
            if (success == null) return;
            if (success) {
                Toast.makeText(requireContext(), R.string.composition_saved, Toast.LENGTH_SHORT).show();
                model.draftUnit = displayUnit;
                fields();
            } else {
                Toast.makeText(requireContext(), R.string.composition_error, Toast.LENGTH_LONG).show();
            }
            model.result.setValue(null);
        });
        binding.compositionSave.setOnClickListener(v -> {
            if (!model.rejected.isEmpty() || !model.add(locale())) Toast.makeText(requireContext(), R.string.composition_invalid, Toast.LENGTH_LONG).show();
        });
    }
    private String unit(BodyCompositionMetric metric, WeightUnit weight) {
        return metric.unit().equals("g") ? weight.symbol() : metric.unit().equals("bp") ? "%" : getString(R.string.composition_index);
    }
    private void fields() {
        if (model.draftUnit == null) return;
        binding.compositionFields.removeAllViews();
        inputs.clear();
        for (BodyCompositionMetric metric : BodyCompositionMetric.all()) {
            TextInputLayout field = new TextInputLayout(requireContext());
            field.setHint(getString(R.string.composition_field, metric.name(), unit(metric, model.draftUnit)));
            TextInputEditText input = new TextInputEditText(field.getContext());
            // Show a numeric keyboard without silently stripping separators from pasted values.
            input.setRawInputType(InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_FLAG_DECIMAL);
            input.setSingleLine(true);
            input.setText(model.draft.get(metric.code()));
            input.setFilters(new InputFilter[]{(source, start, end, dest, dstart, dend) -> {
                if (dest.length() - (dend - dstart) + (end - start) <= 32) return null;
                field.setError(getString(R.string.composition_too_long));
                model.rejected.add(metric.code());
                return dest.subSequence(dstart, dend);
            }});
            input.setEnabled(!Boolean.TRUE.equals(model.busy.getValue()));
            if (model.rejected.contains(metric.code())) field.setError(getString(R.string.composition_too_long));
            field.addView(input);
            inputs.put(metric.code(), input);
            input.addTextChangedListener(new TextWatcher() {
                private String beforeText;
                public void beforeTextChanged(CharSequence s, int start, int count, int after) {
                    beforeText = s.toString();
                }
                public void onTextChanged(CharSequence s, int start, int before, int count) {
                    // A filtered paste can emit a change event with the same old text.
                    if (s.toString().equals(beforeText)) return;
                    if (model.rejected.remove(metric.code())) field.setError(null);
                    if (s.toString().trim().isEmpty()) model.draft.remove(metric.code());
                    else model.draft.put(metric.code(), s.toString());
                }
                public void afterTextChanged(Editable s) {}
            });
            binding.compositionFields.addView(field);
        }
    }
    private int spacing() {
        android.util.TypedValue value = new android.util.TypedValue();
        if (!requireContext().getTheme().resolveAttribute(R.attr.gym_space_m, value, true)) {
            return getResources().getDimensionPixelSize(R.dimen.space_m);
        }
        return android.util.TypedValue.complexToDimensionPixelSize(value.data, getResources().getDisplayMetrics());
    }

    private ZonedDateTime localTime(BodyCompositionRepository.Entry entry) {
        return Instant.ofEpochMilli(entry.measuredAt()).atZone(ZoneOffset.ofTotalSeconds(entry.offsetSeconds()));
    }

    private String dateOf(BodyCompositionRepository.Entry entry) {
        ZonedDateTime time = localTime(entry);
        return getString(R.string.composition_date,
                DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM).withLocale(locale()).format(time),
                DateTimeFormatter.ofLocalizedTime(FormatStyle.SHORT).withLocale(locale()).format(time));
    }

    private void renderTrend() {
        List<BodyCompositionMetric> choices = model.availableMetrics(history);
        binding.compositionTrend.setVisibility(choices.isEmpty() ? View.GONE : View.VISIBLE);
        if (choices.isEmpty()) {
            binding.compositionChart.setOnPointSelectedListener(null);
            binding.compositionChart.setPoints(Collections.emptyList(), null);
            binding.compositionReadout.setText(null);
            return;
        }
        if (!choices.contains(model.selectedMetric)) model.selectedMetric = choices.get(0);
        BodyCompositionMetric metric = model.selectedMetric;
        String symbol = unit(metric, displayUnit);
        binding.compositionMetric.setText(getString(R.string.composition_metric, metric.name()));
        binding.compositionMetric.setEnabled(choices.size() > 1);
        binding.compositionMetric.setOnClickListener(v -> {
            String[] names = new String[choices.size()];
            for (int i = 0; i < choices.size(); i++) names[i] = choices.get(i).name();
            dialog = new MaterialAlertDialogBuilder(requireContext())
                    .setTitle(R.string.composition_choose)
                    .setItems(names, (dialog, index) -> {
                        model.selectedMetric = choices.get(index);
                        if (binding != null) renderTrend();
                    }).show();
        });

        List<BodyCompositionRepository.Entry> readings = model.readings(history);
        int missing = history.entries().size() - readings.size();
        binding.compositionMissing.setVisibility(missing > 0 ? View.VISIBLE : View.GONE);
        binding.compositionMissing.setText(getString(R.string.composition_missing, missing));
        boolean compare = readings.size() >= 2;
        binding.compositionNote.setVisibility(compare ? View.GONE : View.VISIBLE);
        SessionChartView chart = binding.compositionChart;
        chart.setVisibility(compare ? View.VISIBLE : View.GONE);
        showReading(metric, readings.get(readings.size() - 1));
        if (!compare) {
            chart.setOnPointSelectedListener(null);
            chart.setPoints(Collections.emptyList(), null);
            return;
        }
        List<SessionChartView.Point> points = new ArrayList<>();
        DateTimeFormatter day = DateTimeFormatter.ofPattern("dd/MM", locale());
        for (BodyCompositionRepository.Entry entry : readings) {
            points.add(new SessionChartView.Point(entry.values().get(metric.code()),
                    day.format(localTime(entry)), false));
        }
        chart.setPoints(points, value -> metric.formatAxisTick(value, displayUnit, locale()));
        chart.setContentDescription(getString(R.string.composition_description, metric.name(), symbol));
        chart.setOnPointSelectedListener(index -> showReading(metric, readings.get(index)));
    }

    private void showReading(BodyCompositionMetric metric, BodyCompositionRepository.Entry entry) {
        String value = BodyCompositionMetric.format(metric.code(), entry.values().get(metric.code()),
                displayUnit, locale());
        binding.compositionReadout.setText(getString(R.string.composition_readout,
                metric.name(), value, unit(metric, displayUnit), dateOf(entry)));
    }

    private void render() {
        if (binding == null || displayUnit == null || history == null) return;
        renderTrend();
        binding.compositionRows.removeAllViews();
        binding.compositionStatus.setText(history.invalidCount() > 0 ? getString(R.string.composition_omitted, history.invalidCount())
                : history.entries().isEmpty() ? getString(R.string.composition_empty) : "");
        List<BodyCompositionRepository.Entry> entries = new ArrayList<>(history.entries());

        for (BodyCompositionRepository.Entry entry : entries) {
            LinearLayout card = new LinearLayout(requireContext());
            card.setOrientation(LinearLayout.VERTICAL);
            int pad = spacing();
            card.setPadding(0, pad, 0, pad);
            String date = dateOf(entry);
            TextView title = new TextView(requireContext());
            title.setText(date);
            card.addView(title);
            StringBuilder text = new StringBuilder();
            for (BodyCompositionMetric metric : BodyCompositionMetric.all()) {
                Long value = entry.values().get(metric.code());
                if (value == null) continue;
                if (text.length() > 0) text.append("\n");
                text.append(getString(R.string.composition_field, metric.name(),
                        BodyCompositionMetric.format(metric.code(), value, displayUnit, locale()) + " " + unit(metric, displayUnit)));
            }
            TextView values = new TextView(requireContext());
            values.setText(text.toString());
            card.addView(values);
            com.google.android.material.button.MaterialButton delete = new com.google.android.material.button.MaterialButton(requireContext());
            delete.setText(R.string.composition_delete);
            delete.setContentDescription(getString(R.string.composition_delete) + " " + date);
            delete.setEnabled(!Boolean.TRUE.equals(model.busy.getValue()));
            delete.setOnClickListener(v -> dialog = new MaterialAlertDialogBuilder(requireContext())
                    .setMessage(R.string.composition_confirm)
                    .setNegativeButton(android.R.string.cancel, null)
                    .setPositiveButton(R.string.composition_delete, (d,w) -> model.delete(entry.id())).show());
            card.addView(delete);
            binding.compositionRows.addView(card);
        }
    }
    @Override public void onDestroyView() {
        if (dialog != null) dialog.dismiss();
        dialog = null;
        inputs.clear();
        history = null;
        displayUnit = null;
        binding = null;
        super.onDestroyView();
    }
}
