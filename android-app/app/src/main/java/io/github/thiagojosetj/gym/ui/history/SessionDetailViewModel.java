package io.github.thiagojosetj.gym.ui.history;

import androidx.annotation.Nullable;
import androidx.lifecycle.LiveData;
import androidx.lifecycle.MediatorLiveData;
import androidx.lifecycle.MutableLiveData;
import androidx.lifecycle.Transformations;
import androidx.lifecycle.ViewModel;

import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.Objects;
import java.util.Set;

import io.github.thiagojosetj.gym.core.Event;
import io.github.thiagojosetj.gym.data.repository.HistoryRepository;
import io.github.thiagojosetj.gym.data.repository.SettingsRepository;
import io.github.thiagojosetj.gym.domain.model.WeightUnit;
import io.github.thiagojosetj.gym.domain.session.SessionDetail;
import io.github.thiagojosetj.gym.domain.settings.AppSettings;

/** State of the finished-session detail (PRODUCT_SPEC HIS-01, HIS-03, HIS-04), loaded once. */
public final class SessionDetailViewModel extends ViewModel {

    /**
     * Loading, loaded or failed, so the screen can tell "not loaded yet" from "could not open".
     *
     * @param detail            set only when the load succeeded
     * @param expandedExercises ids of the comparison rows showing their sets (HIS-04). Part of the
     *                          state rather than a field of the screen, so a rotation does not
     *                          collapse what the person had just opened
     * @param weightUnit        account display unit for loads and volumes
     */
    public record State(boolean loading, SessionDetail detail, boolean failed,
                        Set<String> expandedExercises, WeightUnit weightUnit) {

        public State {
            expandedExercises = expandedExercises == null
                    ? Collections.emptySet()
                    : Collections.unmodifiableSet(new LinkedHashSet<>(expandedExercises));
            weightUnit = weightUnit == null ? AppSettings.standard().weightUnit() : weightUnit;
        }

        static State loadingState() {
            return new State(true, null, false, Collections.emptySet(),
                    AppSettings.standard().weightUnit());
        }

        public boolean isExpanded(String exerciseId) {
            return expandedExercises.contains(exerciseId);
        }
    }

    private final MediatorLiveData<State> state = new MediatorLiveData<>();
    private final MutableLiveData<Event<Boolean>> ratingFailures = new MutableLiveData<>();
    private final MutableLiveData<Event<Boolean>> noteFailures = new MutableLiveData<>();
    private final HistoryRepository history;
    private final String sessionId;

    // Disk writes and callbacks are delivered in submission order by AppExecutors.
    private long ratingVersion;
    private long noteVersion;
    @Nullable private Integer storedRating;
    @Nullable private String storedNote;
    private boolean detailDone;
    @Nullable
    private SessionDetail loadedDetail;
    private boolean detailFailed;
    private final Set<String> expandedExercises = new LinkedHashSet<>();
    @Nullable
    private WeightUnit currentUnit;

    public SessionDetailViewModel(HistoryRepository history, SettingsRepository settings, String sessionId) {
        this.history = history;
        this.sessionId = sessionId;
        state.setValue(State.loadingState());
        LiveData<WeightUnit> unitSource = Transformations.distinctUntilChanged(
                Transformations.map(settings.observeSettings(), AppSettings::weightUnit));
        state.addSource(unitSource, unit -> {
            currentUnit = unit;
            publish();
        });
        // Loaded once per ViewModel, and never observed: a finished session cannot change, so a
        // rotation does not hit the database again and there is no second emission to wait for.
        history.loadDetail(sessionId, detail -> {
            loadedDetail = detail;
            storedRating = detail.rating();
            storedNote = detail.notes();
            detailFailed = false;
            detailDone = true;
            publish();
        }, error -> {
            loadedDetail = null;
            detailFailed = true;
            detailDone = true;
            publish();
        });
    }

    public LiveData<State> state() {
        return state;
    }

    /** Raised only when a rating could not be written; the screen then shows what IS stored. */
    public LiveData<Event<Boolean>> ratingFailures() {
        return ratingFailures;
    }

    /** The same, for the note. */
    public LiveData<Event<Boolean>> noteFailures() {
        return noteFailures;
    }

    /**
     * Records how the workout felt, or clears it when given null (PRODUCT_SPEC HIS-06).
     *
     * <p>Written on each tap, like the dialog at the end of a workout: there is no save button to
     * press and nothing waiting in memory to be lost (ADR-0031). The screen shows the new value at
     * once, and puts the old one back if the write fails - a star left on screen that is not in
     * the database is the app telling the person something that is not true.
     */
    public void rate(@Nullable Integer rating) {
        State current = state.getValue();
        if (current == null || current.detail() == null) {
            return;
        }
        if (rating != null && (rating < HistoryRepository.MIN_RATING
                || rating > HistoryRepository.MAX_RATING)) {
            ratingFailures.setValue(new Event<>(true));
            return;
        }
        if (Objects.equals(current.detail().rating(), rating)) return;
        long version = ++ratingVersion;
        show(current, rating);
        history.rate(sessionId, rating, saved -> {
            if (Boolean.TRUE.equals(saved)) {
                storedRating = rating;
            } else if (version == ratingVersion) {
                failed(storedRating);
            }
        }, error -> {
            if (version == ratingVersion) failed(storedRating);
        });
    }

    /**
     * Records what the person wrote about the session, or removes it when the text is empty.
     *
     * <p>Called when the field loses focus and again when the screen pauses, never on every
     * keystroke: a write per character would be a transaction per character, and the field is
     * free text with no result riding on it. What is still being typed when the process is killed
     * is lost, which is the rule ADR-0031 already sets for text in typing - a set's unconfirmed
     * values are treated the same way (PRODUCT_SPEC section 6.5).
     *
     * <p>Does nothing when the text has not changed, so pausing the screen does not write on
     * every visit.
     */
    public void note(@Nullable String text) {
        State current = state.getValue();
        if (current == null || current.detail() == null) {
            return;
        }
        String trimmed = text == null ? "" : text.trim();
        String wanted = trimmed.isEmpty() ? null : trimmed;
        String stored = current.detail().notes();
        if (Objects.equals(wanted, stored)) {
            return;
        }
        long version = ++noteVersion;
        loadedDetail = current.detail().withNotes(wanted);
        publish();
        history.note(sessionId, wanted, saved -> {
            if (Boolean.TRUE.equals(saved)) {
                storedNote = wanted;
            } else if (version == noteVersion) {
                noteFailed(storedNote);
            }
        }, error -> {
            if (version == noteVersion) noteFailed(storedNote);
        });
    }

    private void noteFailed(String previous) {
        if (loadedDetail != null) {
            loadedDetail = loadedDetail.withNotes(previous);
            publish();
        }
        noteFailures.setValue(new Event<>(true));
    }

    private void failed(Integer previous) {
        if (loadedDetail != null) {
            loadedDetail = loadedDetail.withRating(previous);
            publish();
        }
        ratingFailures.setValue(new Event<>(true));
    }

    private void show(State current, Integer rating) {
        loadedDetail = current.detail().withRating(rating);
        publish();
    }

    /**
     * Opens or closes one exercise's set-by-set comparison (PRODUCT_SPEC HIS-04).
     *
     * <p>Rewrites the state rather than keeping a second source: the detail itself cannot change,
     * so this is the same screen with one more thing shown, and it arrives in one emission.
     */
    public void toggleSets(String sessionExerciseId) {
        State current = state.getValue();
        if (current == null || current.detail() == null) {
            return;
        }
        if (!expandedExercises.remove(sessionExerciseId)) {
            expandedExercises.add(sessionExerciseId);
        }
        publish();
    }

    private void publish() {
        if (!detailDone || currentUnit == null) {
            return;
        }
        state.setValue(new State(false, loadedDetail, detailFailed, expandedExercises, currentUnit));
    }
}
