package io.github.thiagojosetj.gym.ui.progress;

import androidx.lifecycle.*;
import java.util.*;
import io.github.thiagojosetj.gym.data.repository.BodyCompositionRepository;
import io.github.thiagojosetj.gym.data.repository.SettingsRepository;
import io.github.thiagojosetj.gym.domain.model.WeightUnit;
import io.github.thiagojosetj.gym.domain.progress.BodyCompositionMetric;

public final class BodyCompositionViewModel extends ViewModel {
    final Set<String> rejected = new HashSet<>();
    final Map<String,String> draft = new LinkedHashMap<>();
    final BodyCompositionRepository repository;
    final LiveData<BodyCompositionRepository.History> history;
    final LiveData<WeightUnit> unit;
    final MutableLiveData<Boolean> busy = new MutableLiveData<>(false);
    final MutableLiveData<Boolean> result = new MutableLiveData<>();
    WeightUnit draftUnit;
    BodyCompositionMetric selectedMetric;

    /** The repository orders newest first. Each chart reads oldest first, without filling gaps. */
    List<BodyCompositionMetric> availableMetrics(BodyCompositionRepository.History data) {
        List<BodyCompositionMetric> available = new ArrayList<>();
        for (BodyCompositionMetric metric : BodyCompositionMetric.all()) {
            for (BodyCompositionRepository.Entry entry : data.entries()) {
                if (entry.values().containsKey(metric.code())) {
                    available.add(metric);
                    break;
                }
            }
        }
        return available;
    }

    List<BodyCompositionRepository.Entry> readings(BodyCompositionRepository.History data) {
        List<BodyCompositionRepository.Entry> result = new ArrayList<>();
        for (BodyCompositionRepository.Entry entry : data.entries()) {
            if (entry.values().containsKey(selectedMetric.code())) result.add(entry);
        }
        Collections.reverse(result);
        return result;
    }

    public BodyCompositionViewModel(BodyCompositionRepository repository, SettingsRepository settings) {
        this.repository = repository;
        history = repository.observe();
        unit = Transformations.distinctUntilChanged(Transformations.map(settings.observeSettings(), s -> s.weightUnit()));
    }
    boolean add(Locale locale) {
        if (draftUnit == null || !rejected.isEmpty() || Boolean.TRUE.equals(busy.getValue())) return false;
        Map<String,Long> values = new LinkedHashMap<>();
        try {
            for (Map.Entry<String,String> e : draft.entrySet()) {
                if (!e.getValue().trim().isEmpty())
                    values.put(e.getKey(), BodyCompositionMetric.parse(e.getKey(), e.getValue(), draftUnit, locale));
            }
            BodyCompositionMetric.validate(values);
        } catch (IllegalArgumentException e) { return false; }
        busy.setValue(true);
        repository.add(values, () -> { draft.clear(); busy.setValue(false); result.setValue(true); },
                e -> { busy.setValue(false); result.setValue(false); });
        return true;
    }
    void delete(String id) {
        if (Boolean.TRUE.equals(busy.getValue())) return;
        busy.setValue(true);
        repository.delete(id, () -> { busy.setValue(false); }, e -> {
            busy.setValue(false); result.setValue(false);
        });
    }
}
