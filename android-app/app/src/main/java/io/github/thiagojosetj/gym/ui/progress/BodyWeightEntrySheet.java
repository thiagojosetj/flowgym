package io.github.thiagojosetj.gym.ui.progress;

import android.app.Dialog;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.view.ViewCompat;
import androidx.fragment.app.Fragment;
import androidx.lifecycle.ViewModelProvider;

import com.google.android.material.bottomsheet.BottomSheetBehavior;
import com.google.android.material.bottomsheet.BottomSheetDialog;
import com.google.android.material.bottomsheet.BottomSheetDialogFragment;
import com.google.android.material.datepicker.MaterialDatePicker;
import com.google.android.material.textfield.TextInputEditText;
import com.google.android.material.textfield.TextInputLayout;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.time.format.FormatStyle;
import java.util.EnumMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import io.github.thiagojosetj.gym.AppContainer;
import io.github.thiagojosetj.gym.R;
import io.github.thiagojosetj.gym.databinding.SheetBodyWeightEntryBinding;
import io.github.thiagojosetj.gym.domain.body.BioimpedanceMetric;
import io.github.thiagojosetj.gym.domain.body.BioimpedanceRules;
import io.github.thiagojosetj.gym.domain.body.BodyWeightEntry;
import io.github.thiagojosetj.gym.domain.body.BodyWeightRules;
import io.github.thiagojosetj.gym.domain.model.WeightUnit;
import io.github.thiagojosetj.gym.ui.common.NumberInput;
import io.github.thiagojosetj.gym.ui.common.PickedDays;
import io.github.thiagojosetj.gym.ui.common.ViewModelFactories;

/**
 * Bottom sheet to record or edit a body weight measurement (PRODUCT_SPEC PRG-05).
 */
public class BodyWeightEntrySheet extends BottomSheetDialogFragment {

    private static final String ARG_ENTRY_ID = "entryId";
    private static final String STATE_DATE = "selectedDate";
    private static final String STATE_BIO_OPEN = "bioExpanded";
    private static final String DATE_PICKER_TAG = "body_weight_date_picker";

    private SheetBodyWeightEntryBinding binding;
    private BodyWeightViewModel viewModel;
    @Nullable
    private String editingId;
    private LocalDate selectedDate;

    static BodyWeightEntrySheet newInstance() {
        return new BodyWeightEntrySheet();
    }

    static BodyWeightEntrySheet forEdit(String entryId) {
        BodyWeightEntrySheet sheet = new BodyWeightEntrySheet();
        Bundle args = new Bundle();
        args.putString(ARG_ENTRY_ID, entryId);
        sheet.setArguments(args);
        return sheet;
    }

    @NonNull
    @Override
    public Dialog onCreateDialog(@Nullable Bundle savedInstanceState) {
        BottomSheetDialog dialog = (BottomSheetDialog) super.onCreateDialog(savedInstanceState);
        dialog.getBehavior().setState(BottomSheetBehavior.STATE_EXPANDED);
        dialog.getBehavior().setSkipCollapsed(true);
        return dialog;
    }

    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container,
                             @Nullable Bundle savedInstanceState) {
        binding = SheetBodyWeightEntryBinding.inflate(inflater, container, false);
        return binding.getRoot();
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        Fragment parent = requireParentFragment();
        AppContainer app = ViewModelFactories.container(parent);
        viewModel = new ViewModelProvider(parent, ViewModelFactories.of(BodyWeightViewModel.class,
                () -> new BodyWeightViewModel(app.bodyMeasurements, app.settings, app.clock, app.zone)))
                .get(BodyWeightViewModel.class);

        editingId = getArguments() == null ? null : getArguments().getString(ARG_ENTRY_ID);
        WeightUnit unit = viewModel.currentWeightUnit();
        binding.sheetTitle.setText(editingId == null ? R.string.body_weight_add : R.string.body_weight_edit);
        binding.weightLayout.setSuffixText(unit.symbol());
        binding.muscleMassLayout.setSuffixText(unit.symbol());
        binding.leanMassLayout.setSuffixText(unit.symbol());
        binding.fatMassLayout.setSuffixText(unit.symbol());

        boolean expandBio = false;
        if (savedInstanceState == null) {
            if (editingId != null) {
                BodyWeightEntry existing = viewModel.findEntry(editingId);
                if (existing == null) {
                    dismissAllowingStateLoss();
                    return;
                }
                binding.weightInput.setText(NumberInput.formatDecimal(
                        unit.fromGrams(existing.weightGrams()), locale()));
                binding.notesInput.setText(existing.notes());
                selectedDate = existing.localDate();
                prefillBio(existing.bioimpedance(), unit);
                expandBio = existing.hasBioimpedance();
            } else {
                selectedDate = viewModel.today();
            }
        } else {
            String rawDate = savedInstanceState.getString(STATE_DATE);
            selectedDate = rawDate == null ? viewModel.today() : LocalDate.parse(rawDate);
            expandBio = savedInstanceState.getBoolean(STATE_BIO_OPEN, false);
        }
        setBioExpanded(expandBio);
        updateDateLabel();

        Fragment openPicker = getChildFragmentManager().findFragmentByTag(DATE_PICKER_TAG);
        if (openPicker instanceof MaterialDatePicker) {
            listenTo(asDatePicker(openPicker));
        }

        binding.buttonToggleBioimpedance.setOnClickListener(v -> {
            boolean showing = binding.bioimpedanceSection.getVisibility() == View.VISIBLE;
            setBioExpanded(!showing);
        });
        binding.buttonDate.setOnClickListener(v -> openDatePicker());
        binding.buttonCancel.setOnClickListener(v -> dismiss());
        binding.buttonSave.setOnClickListener(v -> save(unit));
    }

    @Override
    public void onSaveInstanceState(@NonNull Bundle outState) {
        super.onSaveInstanceState(outState);
        if (selectedDate != null) {
            outState.putString(STATE_DATE, selectedDate.toString());
        }
        if (binding != null) {
            outState.putBoolean(STATE_BIO_OPEN,
                    binding.bioimpedanceSection.getVisibility() == View.VISIBLE);
        }
    }

    private void openDatePicker() {
        MaterialDatePicker<Long> picker = MaterialDatePicker.Builder.datePicker()
                .setTitleText(R.string.body_weight_sheet_date)
                .setSelection(PickedDays.millisOf(selectedDate))
                .build();
        listenTo(picker);
        picker.show(getChildFragmentManager(), DATE_PICKER_TAG);
    }

    private void listenTo(MaterialDatePicker<Long> picker) {
        picker.addOnPositiveButtonClickListener(selection -> {
            if (selection == null) {
                return;
            }
            // MaterialDatePicker returns UTC midnight millis regardless of device time zone.
            selectedDate = PickedDays.of(selection);
            updateDateLabel();
        });
    }

    @SuppressWarnings("unchecked")
    private static MaterialDatePicker<Long> asDatePicker(Fragment fragment) {
        return (MaterialDatePicker<Long>) fragment;
    }

    private void updateDateLabel() {
        if (binding != null && selectedDate != null) {
            binding.buttonDate.setText(DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM)
                    .withLocale(locale())
                    .format(selectedDate));
        }
    }

    private void save(WeightUnit unit) {
        binding.weightLayout.setError(null);
        binding.notesLayout.setError(null);
        clearBioErrors();

        String rawWeight = text(binding.weightInput.getText());
        Double parsed;
        try {
            parsed = NumberInput.parseDecimal(rawWeight);
        } catch (NumberFormatException e) {
            binding.weightLayout.setError(getString(R.string.body_weight_error_weight_invalid));
            return;
        }
        Long weightGrams = parsed == null ? null : unit.toGrams(parsed);
        String notes = text(binding.notesInput.getText());

        Map<BioimpedanceMetric, Double> bioValues = new EnumMap<>(BioimpedanceMetric.class);
        boolean bioValid = readBioMetric(BioimpedanceMetric.BODY_FAT_PERCENT,
                binding.bodyFatLayout, binding.bodyFatInput, unit, bioValues);
        bioValid &= readBioMetric(BioimpedanceMetric.MUSCLE_MASS_GRAMS,
                binding.muscleMassLayout, binding.muscleMassInput, unit, bioValues);
        bioValid &= readBioMetric(BioimpedanceMetric.LEAN_MASS_GRAMS,
                binding.leanMassLayout, binding.leanMassInput, unit, bioValues);
        bioValid &= readBioMetric(BioimpedanceMetric.FAT_MASS_GRAMS,
                binding.fatMassLayout, binding.fatMassInput, unit, bioValues);
        bioValid &= readBioMetric(BioimpedanceMetric.WATER_PERCENT,
                binding.waterLayout, binding.waterInput, unit, bioValues);
        bioValid &= readBioMetric(BioimpedanceMetric.VISCERAL_FAT,
                binding.visceralFatLayout, binding.visceralFatInput, unit, bioValues);

        List<BodyWeightRules.Error> errors =
                BodyWeightRules.validate(weightGrams, selectedDate, notes);
        if (!errors.isEmpty() || !bioValid) {
            if (!errors.isEmpty()) {
                showErrors(errors, unit);
            }
            if (!bioValid) {
                setBioExpanded(true);
            }
            return;
        }
        if (editingId == null) {
            viewModel.record(weightGrams, selectedDate, notes, bioValues);
        } else {
            viewModel.update(editingId, weightGrams, selectedDate, notes, bioValues);
        }
        dismiss();
    }

    private void setBioExpanded(boolean expanded) {
        binding.bioimpedanceSection.setVisibility(expanded ? View.VISIBLE : View.GONE);
        ViewCompat.setStateDescription(binding.buttonToggleBioimpedance, getString(expanded
                ? R.string.body_bio_state_expanded
                : R.string.body_bio_state_collapsed));
    }

    private boolean readBioMetric(BioimpedanceMetric metric, TextInputLayout layout,
                                  TextInputEditText input, WeightUnit unit,
                                  Map<BioimpedanceMetric, Double> out) {
        String raw = text(input.getText()).trim();
        if (raw.isEmpty()) {
            return true;
        }
        Double parsed;
        try {
            parsed = NumberInput.parseDecimal(raw);
        } catch (NumberFormatException e) {
            layout.setError(getString(R.string.body_bio_invalid_number));
            return false;
        }
        if (parsed == null) {
            return true;
        }
        double stored = metric.isMassInGrams() ? (double) unit.toGrams(parsed) : parsed;
        if (!BioimpedanceRules.isValid(metric, stored)) {
            layout.setError(getString(R.string.body_bio_out_of_range,
                    formatBioBound(metric, metric.minValue(), unit),
                    formatBioBound(metric, metric.maxValue(), unit)));
            return false;
        }
        out.put(metric, stored);
        return true;
    }

    private String formatBioBound(BioimpedanceMetric metric, double value, WeightUnit unit) {
        if (metric.isMassInGrams()) {
            return loadText(Math.round(value), unit);
        }
        String formatted = NumberInput.formatDecimal(value, locale());
        return "%".equals(metric.storageUnit()) ? formatted + "%" : formatted;
    }

    private void prefillBio(Map<BioimpedanceMetric, Double> bio, WeightUnit unit) {
        prefillField(bio.get(BioimpedanceMetric.BODY_FAT_PERCENT), binding.bodyFatInput, false, unit);
        prefillField(bio.get(BioimpedanceMetric.MUSCLE_MASS_GRAMS), binding.muscleMassInput, true, unit);
        prefillField(bio.get(BioimpedanceMetric.LEAN_MASS_GRAMS), binding.leanMassInput, true, unit);
        prefillField(bio.get(BioimpedanceMetric.FAT_MASS_GRAMS), binding.fatMassInput, true, unit);
        prefillField(bio.get(BioimpedanceMetric.WATER_PERCENT), binding.waterInput, false, unit);
        prefillField(bio.get(BioimpedanceMetric.VISCERAL_FAT), binding.visceralFatInput, false, unit);
    }

    private void prefillField(@Nullable Double value, TextInputEditText input,
                              boolean isMass, WeightUnit unit) {
        if (value == null) {
            input.setText("");
            return;
        }
        double display = isMass ? unit.fromGrams(Math.round(value)) : value;
        input.setText(NumberInput.formatDecimal(display, locale()));
    }

    private void clearBioErrors() {
        binding.bodyFatLayout.setError(null);
        binding.muscleMassLayout.setError(null);
        binding.leanMassLayout.setError(null);
        binding.fatMassLayout.setError(null);
        binding.waterLayout.setError(null);
        binding.visceralFatLayout.setError(null);
    }

    private void showErrors(List<BodyWeightRules.Error> errors, WeightUnit unit) {
        for (BodyWeightRules.Error error : errors) {
            switch (error) {
                case WEIGHT_REQUIRED -> binding.weightLayout.setError(
                        getString(R.string.body_weight_error_weight_required));
                case WEIGHT_OUT_OF_RANGE -> binding.weightLayout.setError(getString(
                        R.string.body_weight_error_weight_range,
                        loadText(BodyWeightRules.MIN_WEIGHT_GRAMS, unit),
                        loadText(BodyWeightRules.MAX_WEIGHT_GRAMS, unit)));
                case NOTES_TOO_LONG -> binding.notesLayout.setError(
                        getString(R.string.body_weight_error_notes_long, BodyWeightRules.MAX_NOTES_LENGTH));
                case DATE_REQUIRED -> {
                    // selectedDate is always initialized to today or existing date.
                }
            }
        }
    }

    private String loadText(long grams, WeightUnit unit) {
        return getString(R.string.session_weight_value,
                NumberInput.formatDecimal(unit.fromGrams(grams), locale()), unit.symbol());
    }

    private Locale locale() {
        return getResources().getConfiguration().getLocales().get(0);
    }

    private static String text(@Nullable CharSequence value) {
        return value == null ? "" : value.toString();
    }

    @Override
    public void onDestroyView() {
        super.onDestroyView();
        binding = null;
    }
}
