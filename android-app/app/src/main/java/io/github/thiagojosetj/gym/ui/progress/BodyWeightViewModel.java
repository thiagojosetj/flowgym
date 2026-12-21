package io.github.thiagojosetj.gym.ui.progress;

import androidx.lifecycle.LiveData;
import androidx.lifecycle.MutableLiveData;
import androidx.lifecycle.Transformations;
import androidx.lifecycle.ViewModel;

import io.github.thiagojosetj.gym.data.repository.BodyWeightRepository;
import io.github.thiagojosetj.gym.data.repository.SettingsRepository;
import io.github.thiagojosetj.gym.domain.model.Weight;
import io.github.thiagojosetj.gym.domain.model.WeightUnit;
import io.github.thiagojosetj.gym.ui.common.NumberInput;

public final class BodyWeightViewModel extends ViewModel {
    public enum Operation { ADD, DELETE }
    public record Result(Operation operation, boolean success) {}

    private final BodyWeightRepository repository;
    private final LiveData<BodyWeightRepository.History> entries;
    private final LiveData<WeightUnit> unit;
    private final MutableLiveData<Result> result = new MutableLiveData<>();
    private final MutableLiveData<Boolean> saving = new MutableLiveData<>(false);

    public BodyWeightViewModel(BodyWeightRepository repository, SettingsRepository settings) {
        this.repository = repository;
        entries = repository.observe();
        unit = Transformations.distinctUntilChanged(
                Transformations.map(settings.observeSettings(), s -> s.weightUnit()));
    }

    public LiveData<BodyWeightRepository.History> entries() { return entries; }
    public LiveData<Boolean> saving() { return saving; }
    public LiveData<WeightUnit> unit() { return unit; }
    public LiveData<Result> result() { return result; }

    /** Returns false for invalid input or while a write is in progress. */
    public boolean add(String text, WeightUnit inputUnit) {
        if (Boolean.TRUE.equals(saving.getValue()) || inputUnit == null) return false;
        try {
            Double value = NumberInput.parseDecimal(text);
            if (value == null || value <= 0) return false;
            Weight weight = Weight.of(value, inputUnit);
            if (weight.grams() <= 0) return false;
            saving.setValue(true);
            repository.add(weight, () -> complete(Operation.ADD, true),
                    error -> complete(Operation.ADD, false));
            return true;
        } catch (IllegalArgumentException error) {
            return false;
        }
    }

    public void delete(String id) {
        if (Boolean.TRUE.equals(saving.getValue())) return;
        saving.setValue(true);
        repository.delete(id, () -> complete(Operation.DELETE, true),
                error -> complete(Operation.DELETE, false));
    }

    private void complete(Operation operation, boolean success) {
        saving.setValue(false);
        result.setValue(new Result(operation, success));
    }

    public void consumeResult() { result.setValue(null); }
}
