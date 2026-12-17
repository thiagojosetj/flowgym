package io.github.thiagojosetj.gym.ui.progress;

import androidx.annotation.Nullable;
import androidx.lifecycle.LiveData;
import androidx.lifecycle.MutableLiveData;
import androidx.lifecycle.Transformations;
import androidx.lifecycle.ViewModel;

import java.time.Clock;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.Map;

import io.github.thiagojosetj.gym.core.Event;
import io.github.thiagojosetj.gym.data.repository.BodyMeasurementRepository;
import io.github.thiagojosetj.gym.data.repository.SettingsRepository;
import io.github.thiagojosetj.gym.domain.body.BioimpedanceMetric;
import io.github.thiagojosetj.gym.domain.body.BodyChartMetric;
import io.github.thiagojosetj.gym.domain.body.BodyMetricSeries;
import io.github.thiagojosetj.gym.domain.body.BodyWeightEntry;
import io.github.thiagojosetj.gym.domain.body.BodyWeightHistory;
import io.github.thiagojosetj.gym.domain.model.WeightUnit;
import io.github.thiagojosetj.gym.domain.progress.ProgressWindow;
import io.github.thiagojosetj.gym.domain.settings.AppSettings;
import io.github.thiagojosetj.gym.ui.common.Today;

/**
 * State of "Peso corporal" (PRODUCT_SPEC PRG-05 & §15): single observed state combining the
 * complete body weight history, active window filter, selected chart metric, and display unit.
 */
public final class BodyWeightViewModel extends ViewModel {

    public enum Message {
        SAVED, UPDATED, DELETED, FAILED
    }

    public record State(BodyWeightHistory history, ProgressWindow window,
                        List<BodyWeightEntry> shown, WeightUnit weightUnit,
                        List<BodyChartMetric> availableMetrics, BodyChartMetric selectedMetric,
                        BodyMetricSeries chartSeries) {
        public State {
            weightUnit = weightUnit == null ? AppSettings.standard().weightUnit() : weightUnit;
            selectedMetric = selectedMetric == null ? BodyChartMetric.BODY_WEIGHT : selectedMetric;
        }
    }

    private final BodyMeasurementRepository repository;
    private final Clock clock;
    private final ZoneId zone;
    private final MutableLiveData<ProgressWindow> window = new MutableLiveData<>(ProgressWindow.ALL);
    private final MutableLiveData<BodyChartMetric> selectedMetric =
            new MutableLiveData<>(BodyChartMetric.BODY_WEIGHT);
    private final MutableLiveData<Event<Message>> messages = new MutableLiveData<>();
    private final LiveData<State> state;
    private boolean mutating;

    public BodyWeightViewModel(BodyMeasurementRepository repository, SettingsRepository settings,
                               Clock clock, ZoneId zone) {
        this.repository = repository;
        this.clock = clock;
        this.zone = zone;
        LiveData<WeightUnit> unit = Transformations.distinctUntilChanged(
                Transformations.map(settings.observeSettings(), AppSettings::weightUnit));
        this.state = Transformations.switchMap(repository.observeBodyWeightHistory(), history ->
                Transformations.switchMap(window, activeWindow ->
                        Transformations.switchMap(selectedMetric, metric ->
                                Transformations.map(unit, weightUnit ->
                                        toState(history, activeWindow, metric, weightUnit)))));
    }

    public LiveData<State> state() {
        return state;
    }

    public LiveData<Event<Message>> messages() {
        return messages;
    }

    public void show(ProgressWindow next) {
        if (next != null && next != window.getValue()) {
            window.setValue(next);
        }
    }

    public void selectMetric(BodyChartMetric metric) {
        if (metric != null && metric != selectedMetric.getValue()) {
            selectedMetric.setValue(metric);
        }
    }

    public void record(long weightGrams, LocalDate date, @Nullable String notes) {
        record(weightGrams, date, notes, null);
    }

    public void record(long weightGrams, LocalDate date, @Nullable String notes,
                       @Nullable Map<BioimpedanceMetric, Double> bioimpedance) {
        if (mutating) {
            return;
        }
        mutating = true;
        repository.recordBodyWeight(weightGrams, date, notes, bioimpedance,
                id -> {
                    mutating = false;
                    messages.setValue(new Event<>(Message.SAVED));
                },
                error -> {
                    mutating = false;
                    messages.setValue(new Event<>(Message.FAILED));
                });
    }

    public void update(String id, long weightGrams, LocalDate date, @Nullable String notes) {
        update(id, weightGrams, date, notes, null);
    }

    public void update(String id, long weightGrams, LocalDate date, @Nullable String notes,
                       @Nullable Map<BioimpedanceMetric, Double> bioimpedance) {
        if (mutating) {
            return;
        }
        mutating = true;
        repository.updateBodyWeight(id, weightGrams, date, notes, bioimpedance,
                () -> {
                    mutating = false;
                    messages.setValue(new Event<>(Message.UPDATED));
                },
                error -> {
                    mutating = false;
                    messages.setValue(new Event<>(Message.FAILED));
                });
    }

    public void delete(String id) {
        if (mutating) {
            return;
        }
        mutating = true;
        repository.deleteMeasurement(id,
                () -> {
                    mutating = false;
                    messages.setValue(new Event<>(Message.DELETED));
                },
                error -> {
                    mutating = false;
                    messages.setValue(new Event<>(Message.FAILED));
                });
    }

    @Nullable
    public BodyWeightEntry findEntry(String id) {
        State current = state.getValue();
        if (current == null || id == null) {
            return null;
        }
        for (BodyWeightEntry entry : current.history().entriesNewestFirst()) {
            if (entry.id().equals(id)) {
                return entry;
            }
        }
        return null;
    }

    public WeightUnit currentWeightUnit() {
        State current = state.getValue();
        return current != null ? current.weightUnit() : AppSettings.standard().weightUnit();
    }

    public LocalDate today() {
        return Today.of(clock, zone);
    }

    private static State toState(BodyWeightHistory history, ProgressWindow requested,
                                 BodyChartMetric requestedMetric, WeightUnit weightUnit) {
        BodyWeightHistory effectiveHistory = history == null ? BodyWeightHistory.empty() : history;
        ProgressWindow effectiveWindow = requested == null ? ProgressWindow.ALL : requested;
        // If deletions drop the total below a selected narrowing window, fall back to ALL so a
        // disabled window button is never left checked.
        if (effectiveWindow != ProgressWindow.ALL && !effectiveWindow.narrows(effectiveHistory.size())) {
            effectiveWindow = ProgressWindow.ALL;
        }
        List<BodyWeightEntry> shown = effectiveHistory.windowEntries(effectiveWindow);
        List<BodyChartMetric> availableMetrics = effectiveHistory.availableChartMetrics();
        BodyChartMetric effectiveMetric = requestedMetric == null
                ? BodyChartMetric.BODY_WEIGHT
                : requestedMetric;
        // If the last entry carrying the selected bioimpedance metric was deleted or cleared,
        // fall back to body weight instead of holding onto a hidden metric.
        if (!availableMetrics.contains(effectiveMetric)) {
            effectiveMetric = BodyChartMetric.BODY_WEIGHT;
        }
        BodyMetricSeries chartSeries = effectiveHistory.chartSeries(effectiveMetric, effectiveWindow);
        return new State(effectiveHistory, effectiveWindow, shown, weightUnit,
                availableMetrics, effectiveMetric, chartSeries);
    }
}
