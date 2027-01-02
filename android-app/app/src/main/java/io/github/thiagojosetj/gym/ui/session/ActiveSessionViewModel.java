package io.github.thiagojosetj.gym.ui.session;

import android.content.res.Resources;

import androidx.annotation.Nullable;
import androidx.lifecycle.LiveData;
import androidx.lifecycle.MediatorLiveData;
import androidx.lifecycle.MutableLiveData;
import androidx.lifecycle.ViewModel;

import java.time.Clock;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import io.github.thiagojosetj.gym.core.Event;
import io.github.thiagojosetj.gym.data.repository.ActiveSessionRepository;
import io.github.thiagojosetj.gym.data.repository.HistoryRepository;
import io.github.thiagojosetj.gym.data.repository.SettingsRepository;
import io.github.thiagojosetj.gym.data.repository.TechniqueRepository;
import io.github.thiagojosetj.gym.domain.model.SideMode;
import io.github.thiagojosetj.gym.domain.model.Weight;
import io.github.thiagojosetj.gym.domain.model.WeightUnit;
import io.github.thiagojosetj.gym.domain.session.ActiveSession;
import io.github.thiagojosetj.gym.domain.session.FinishReview;
import io.github.thiagojosetj.gym.domain.session.LoggedSet;
import io.github.thiagojosetj.gym.domain.session.SessionExercise;
import io.github.thiagojosetj.gym.domain.session.SessionSummary;
import io.github.thiagojosetj.gym.domain.session.SetStatus;
import io.github.thiagojosetj.gym.domain.session.SetValues;
import io.github.thiagojosetj.gym.domain.settings.AppSettings;
import io.github.thiagojosetj.gym.domain.technique.TechniqueCatalog;
import io.github.thiagojosetj.gym.ui.common.NumberInput;

/**
 * State of the active-workout screen. It owns almost nothing: the session comes from the database and
 * every action goes straight back to it (ADR-0031). The only things kept here are what cannot be
 * persisted yet - the text being typed and which cards are collapsed.
 */
public final class ActiveSessionViewModel extends ViewModel {

    /** One-shot outcomes for the screen. */
    public enum SessionEvent {
        FINISHED, DISCARDED, ACTION_FAILED, FINISH_FAILED, INVALID_DRAFT, REVIEW_CHANGED,
        /** A per-side set was confirmed with one side blank: half a result is not a result. */
        PER_SIDE_INCOMPLETE
    }

    private final ActiveSessionRepository sessions;
    /** Rating is a write on a FINISHED session, which is this repository's side of the line. */
    private final HistoryRepository history;
    private final Clock clock;
    private final String sessionId;
    private final SessionRowBuilder rowBuilder;

    private final LiveData<ActiveSession> session;
    private final LiveData<AppSettings> settings;
    private final TickerLiveData ticker;
    private final MutableLiveData<Event<SessionEvent>> events = new MutableLiveData<>();
    private final MediatorLiveData<List<SessionRow>> rows = new MediatorLiveData<>();
    private final MutableLiveData<Integer> localChanges = new MutableLiveData<>(0);
    /** Loaded once; null while loading and again if the read failed, so the UI can say so. */
    private final MutableLiveData<TechniqueCatalog> techniques = new MutableLiveData<>();

    private final Set<String> collapsed = new HashSet<>();
    private final Map<String, SetDraft> drafts = new HashMap<>();
    @Nullable
    private WeightUnit lastWeightUnit;

    @Nullable
    private SessionSummary summary;
    /** True once the summary has been shown, so a rotation does not pop it up again forever. */
    private boolean summaryShown;
    private boolean ending;
    private final Set<String> pendingRows = new HashSet<>();
    private final Set<String> confirmedRows = new HashSet<>();

    public ActiveSessionViewModel(ActiveSessionRepository sessions, TechniqueRepository techniqueRepository,
                                  HistoryRepository history, SettingsRepository settingsRepository,
                                  Clock clock, Resources resources, String sessionId) {
        this.sessions = sessions;
        this.history = history;
        this.clock = clock;
        this.sessionId = sessionId;
        this.rowBuilder = new SessionRowBuilder(resources);
        this.session = sessions.observeSession(sessionId);
        this.settings = settingsRepository.observeSettings();
        this.ticker = new TickerLiveData(clock);
        rows.addSource(session, current -> {
            // A successful callback can also mean "keep the last set". Only the database
            // snapshot tells us which drafts were actually deleted, including cascaded drops.
            if (current != null) {
                drafts.keySet().removeIf(id -> locate(current, id) == null);
                confirmedRows.removeIf(id -> !awaitingConfirmation(current, id));
            }
            rebuildRows();
        });
        rows.addSource(settings, this::onSettingsChanged);
        rows.addSource(localChanges, ignored -> rebuildRows());
        techniqueRepository.loadCatalog(techniques::setValue, error -> techniques.setValue(null));
    }

    public WeightUnit currentWeightUnit() {
        AppSettings current = settings.getValue();
        return current != null ? current.weightUnit() : AppSettings.standard().weightUnit();
    }

    private boolean prefillFromPrevious() {
        AppSettings current = settings.getValue();
        return current != null
                ? current.prefillFromPrevious()
                : AppSettings.standard().prefillFromPrevious();
    }

    public String sessionId() {
        return sessionId;
    }

    public LiveData<ActiveSession> session() {
        return session;
    }

    /** Emits every second while the screen is visible; only the time views observe it. */
    public LiveData<Long> ticker() {
        return ticker;
    }

    /** Techniques available for a set; null means the catalog could not be read. */
    public LiveData<TechniqueCatalog> techniques() {
        return techniques;
    }

    public LiveData<List<SessionRow>> rows() {
        return rows;
    }

    public LiveData<Event<SessionEvent>> events() {
        return events;
    }

    @Nullable
    public SessionSummary summary() {
        return summary;
    }

    /** The summary survives a rotation: it is state, not a one-shot event. */
    public boolean hasUnshownSummary() {
        return summary != null && !summaryShown;
    }

    public void onSummaryShown() {
        summaryShown = true;
    }

    public long now() {
        return clock.millis();
    }

    // ------------------------------------------------------------------ list state

    public void toggleCollapsed(String sessionExerciseId) {
        if (!collapsed.remove(sessionExerciseId)) {
            collapsed.add(sessionExerciseId);
        }
        bumpLocalChanges();
    }

    /** Stores what is being typed. Deliberately does not touch the database or re-emit the list. */
    public void onWeightTyped(String setId, String text) {
        drafts.put(setId, draftOf(setId).withWeight(text));
    }

    public void onRepsTyped(String setId, String text) {
        drafts.put(setId, draftOf(setId).withReps(text));
    }

    public void onRepsLeftTyped(String setId, String text) {
        drafts.put(setId, draftOf(setId).withRepsLeft(text));
    }

    public void onRepsRightTyped(String setId, String text) {
        drafts.put(setId, draftOf(setId).withRepsRight(text));
    }

    /** Called when a field loses focus and when the screen stops: keeps typing across a restart. */
    public void flushDraft(String setId) {
        flushDraft(setId, currentWeightUnit());
    }

    private void flushDraft(String setId, WeightUnit unit) {
        SetDraft draft = drafts.get(setId);
        if (draft == null) {
            return; // nothing was typed at all
        }
        // A draft that is deliberately BLANK is still a value: the user erased a number and expects
        // it to stay erased, even if the process dies (found in review).
        ActiveSession current = session.getValue();
        if (current == null) {
            return;
        }
        Located row = locate(current, setId);
        if (row == null || row.set().isCompleted()) {
            return;
        }
        SessionExercise exercise = row.exercise();
        LoggedSet set = row.set();
        SetValues parsed = parse(exercise, set, draft, unit);
        if (parsed != null) {
            sessions.saveTypedValues(sessionId, setId, parsed);
        }
    }

    public void flushAllDrafts() {
        flushAllDrafts(currentWeightUnit());
    }

    private void flushAllDrafts(WeightUnit unit) {
        for (String setId : new HashSet<>(drafts.keySet())) {
            flushDraft(setId, unit);
        }
    }

    // ------------------------------------------------------------------ actions

    /**
     * Confirms a set with what is on screen. An empty field adopts the suggestion, because that is
     * what the user is looking at - but only here, when they explicitly say the set is done.
     */
    public void confirmSet(String setId) {
        ActiveSession current = session.getValue();
        if (current == null) {
            return;
        }
        Located row = locate(current, setId);
        if (row == null) {
            return;
        }
        SessionExercise exercise = row.exercise();
        LoggedSet set = row.set();
        if (ending || set.isCompleted() || confirmedRows.contains(setId)) return;
        SetValues typed = parse(exercise, set, drafts.get(setId), currentWeightUnit());
        if (typed == null) {
            events.setValue(new Event<>(SessionEvent.ACTION_FAILED));
            return;
        }
        // Checked on what the user actually entered, BEFORE any suggestion is adopted. Checking it
        // afterwards is useless: withSuggestion has already filled the blank side by then, so the
        // guard could only ever fire when there happened to be nothing to adopt - which made the
        // same visible state (E typed, D blank) complete or refuse depending on whether the draft
        // had been flushed to the database yet. Found by a test written against the documented
        // behaviour, which the code did not have.
        //
        // Half entered is refused, because per-side exists precisely for sides that DIFFER: filling
        // D from the plan when the user typed E records a number they did not perform, and
        // FinishReview would call that same set "partial" (PRODUCT_SPEC section 8).
        //
        // Neither side entered is allowed through to the suggestion, which then fills both. That is
        // the same "I did what was planned" the single combined field already means when it is
        // confirmed empty, so the two modes stay consistent with each other.
        if (exercise.sideMode() == SideMode.PER_SIDE && exercise.isUnilateral()
                && (typed.repsLeft() == null) != (typed.repsRight() == null)) {
            events.setValue(new Event<>(SessionEvent.PER_SIDE_INCOMPLETE));
            return;
        }
        SetValues values = withSuggestion(typed, set.suggestion(prefillFromPrevious()), exercise);
        if (!pendingRows.add(setId)) return;
        SetDraft submitted = drafts.get(setId);
        sessions.confirmSet(sessionId, setId, values, () -> {
            pendingRows.remove(setId);
            if (awaitingConfirmation(session.getValue(), setId)) confirmedRows.add(setId);
            forgetDraft(setId, submitted);
        }, error -> rowFailed(setId, error));
    }

    public void undoSet(String setId) {
        if (ending || !pendingRows.add(setId)) return;
        sessions.unconfirmSet(sessionId, setId, () -> {
            pendingRows.remove(setId);
            confirmedRows.remove(setId);
        }, error -> rowFailed(setId, error));
    }

    public void addSet(String sessionExerciseId) {
        sessions.addSet(sessionId, sessionExerciseId, this::noop, this::onActionFailed);
    }

    public void removeSet(String sessionExerciseId, String setId) {
        if (ending || !pendingRows.add(setId)) return;
        sessions.removeSet(sessionId, sessionExerciseId, setId,
                () -> pendingRows.remove(setId), error -> rowFailed(setId, error));
    }

    /**
     * Adds a drop to a set: a child row that belongs to it, not another set (PRODUCT_SPEC 9.1).
     * Takes the id of the SET, and the drop goes after the ones it already has.
     */
    public void addSegment(String setId) {
        sessions.addSegment(sessionId, setId, this::noop, this::onActionFailed);
    }

    /**
     * Removes one drop by its OWN id. Passing its set's id here would ask for a different, much
     * larger delete, and the repository refuses it. The set and its other drops stay.
     */
    public void removeSegment(String segmentId) {
        if (ending || !pendingRows.add(segmentId)) return;
        sessions.removeSegment(sessionId, segmentId,
                () -> pendingRows.remove(segmentId), error -> rowFailed(segmentId, error));
    }

    public void setTechnique(String setId, @Nullable String techniqueId) {
        sessions.setSetTechnique(sessionId, setId, techniqueId, this::noop, this::onActionFailed);
    }

    public void note(boolean exercise, String id, @Nullable String text) {
        if (exercise) sessions.setExerciseNotes(sessionId, id, text, this::noop, this::onActionFailed);
        else sessions.setSetNotes(sessionId, id, text, this::noop, this::onActionFailed);
    }

    public void pause() {
        flushAllDrafts();
        sessions.pause(sessionId, this::noop, this::onActionFailed);
    }

    public void resume() {
        sessions.resume(sessionId, this::noop, this::onActionFailed);
    }

    public void adjustRest(int deltaSeconds) {
        sessions.adjustRest(sessionId, deltaSeconds, this::noop, this::onActionFailed);
    }

    public void skipRest() {
        sessions.skipRest(sessionId, this::noop, this::onActionFailed);
    }

    /** Parse exactly what a focus change would save, including explicit erasures and drops. */
    @Nullable
    private Map<String, SetValues> pendingValues(ActiveSession current) {
        Map<String, SetValues> edits = new HashMap<>();
        WeightUnit unit = currentWeightUnit();
        for (Map.Entry<String, SetDraft> entry : drafts.entrySet()) {
            Located row = locate(current, entry.getKey());
            if (row == null || row.set().status() != SetStatus.PENDING) continue;
            SetValues parsed = parse(row.exercise(), row.set(), entry.getValue(), unit);
            if (parsed == null) {
                events.setValue(new Event<>(SessionEvent.INVALID_DRAFT));
                return null;
            }
            edits.put(entry.getKey(), parsed);
        }
        return edits;
    }

    /** A preview does not save the draft or convert a suggested value into a performed set. */
    @Nullable
    public FinishReview finishReview() {
        ActiveSession current = session.getValue();
        if (current == null) return null;
        Map<String, SetValues> edits = pendingValues(current);
        return edits == null ? null : current.finishReview(edits);
    }

    /** The fields can change before a dialog callback, even if the set counts stay the same. */
    private boolean stillCurrent(FinishReview reviewed) {
        FinishReview current = finishReview();
        if (current == null) return false;
        if (reviewed.showsSameValues(current)) return true;
        events.setValue(new Event<>(SessionEvent.REVIEW_CHANGED));
        return false;
    }

    public void finish(FinishReview review) {
        if (ending || !stillCurrent(review)) return;
        ending = true;
        sessions.finish(sessionId, review, result -> {
            summary = result;
            events.setValue(new Event<>(SessionEvent.FINISHED));
        }, this::endingFailed);
    }

    /**
     * Records how the session felt, as soon as the number is tapped.
     *
     * <p>Written per tap rather than held until the dialog is closed: the summary dialog also
     * closes on back, and a rating waiting in memory would be lost without a word (ADR-0031).
     * Failures are silent on purpose - the workout is already saved, and an error toast over a
     * summary would suggest something worse went wrong than an optional number not sticking.
     */
    public void rate(@Nullable Integer rating) {
        if (summary == null) {
            return; // nothing finished to rate
        }
        history.rate(sessionId, rating, saved -> { }, error -> { });
    }

    public void discard(FinishReview review) {
        if (ending || !stillCurrent(review) || !review.wouldRecordNothing()) return;
        ending = true;
        sessions.discard(sessionId, review, () -> events.setValue(new Event<>(SessionEvent.DISCARDED)),
                this::endingFailed);
    }

    private void endingFailed(Throwable error) {
        ending = false;
        events.setValue(new Event<>(error instanceof ActiveSessionRepository.ReviewChangedException
                ? SessionEvent.REVIEW_CHANGED : SessionEvent.FINISH_FAILED));
    }

    // Keep the duplicate-tap guard only until Room shows the confirmation. Undoing a
    // parent set can make its segments pending again without a separate undo callback.
    private static boolean awaitingConfirmation(@Nullable ActiveSession current, String id) {
        Located row = current == null ? null : locate(current, id);
        return row != null && !row.set().isCompleted();
    }

    private void forgetDraft(String id, SetDraft submitted) {
        // A user may have typed again while the write was in flight.
        if (drafts.get(id) == submitted) drafts.remove(id);
    }

    private void rowFailed(String id, Throwable error) {
        pendingRows.remove(id);
        onActionFailed(error);
    }

    // ------------------------------------------------------------------ internals

    private void onSettingsChanged(@Nullable AppSettings next) {
        WeightUnit nextUnit = next != null ? next.weightUnit() : AppSettings.standard().weightUnit();
        if (lastWeightUnit != null && lastWeightUnit != nextUnit && !drafts.isEmpty()) {
            // Convert any in-flight text under the unit it was typed in before re-rendering in the new unit.
            flushAllDrafts(lastWeightUnit);
            drafts.clear();
        }
        lastWeightUnit = nextUnit;
        rebuildRows();
    }

    private void rebuildRows() {
        ActiveSession current = session.getValue();
        rows.setValue(current == null
                ? Collections.emptyList()
                : rowBuilder.build(current, collapsed, drafts, currentWeightUnit(),
                        prefillFromPrevious()));
    }

    private void bumpLocalChanges() {
        Integer value = localChanges.getValue();
        localChanges.setValue(value == null ? 1 : value + 1);
    }

    /** A row that holds values - a set OR one of its drops - and the exercise it belongs to. */
    private record Located(SessionExercise exercise, LoggedSet set) {
    }

    /**
     * Finds a set or a drop by id. {@link ActiveSession#setById} and {@code exerciseOfSet} only
     * look at SETS, and a drop is nested inside its set, so asked for a drop they answer null. Every
     * write that starts from them would then return without a word: the drop's typed numbers would
     * never reach the database and its check button would do nothing, with no error to point at.
     */
    @Nullable
    private static Located locate(ActiveSession current, String rowId) {
        for (SessionExercise exercise : current.exercises()) {
            for (LoggedSet set : exercise.sets()) {
                if (set.id().equals(rowId)) {
                    return new Located(exercise, set);
                }
                for (LoggedSet segment : set.segments()) {
                    if (segment.id().equals(rowId)) {
                        return new Located(exercise, segment);
                    }
                }
            }
        }
        return null;
    }

    private SetDraft draftOf(String setId) {
        SetDraft draft = drafts.get(setId);
        return draft == null ? SetDraft.EMPTY : draft;
    }

    /** Parses the typed text; null means the text is not a number the app can accept. */
    @Nullable
    private SetValues parse(SessionExercise exercise, LoggedSet set, @Nullable SetDraft draft, WeightUnit unit) {
        boolean timed = exercise.trackingType().usesDuration() && !exercise.trackingType().usesReps();
        boolean perSide = !timed && exercise.isUnilateral()
                && exercise.sideMode() == SideMode.PER_SIDE;
        Weight weight = set.values().weight();
        Integer reps = set.values().reps();
        Integer repsLeft = set.values().repsLeft();
        Integer repsRight = set.values().repsRight();
        Integer duration = set.values().durationSeconds();
        if (draft != null) {
            try {
                if (draft.weightText() != null) {
                    // A typed 0 is a result (an unloaded or assisted set), not an empty field:
                    // collapsing it to null let withSuggestion replace it with last time's load.
                    Double value = NumberInput.parseDecimal(trimSeparator(draft.weightText()));
                    weight = value == null ? null : Weight.of(value, unit);
                }
                if (draft.repsText() != null) {
                    Integer value = NumberInput.parseWholeNumber(draft.repsText());
                    if (timed) {
                        duration = value;
                    } else {
                        reps = value;
                    }
                }
                if (draft.repsLeftText() != null) {
                    repsLeft = NumberInput.parseWholeNumber(draft.repsLeftText());
                }
                if (draft.repsRightText() != null) {
                    repsRight = NumberInput.parseWholeNumber(draft.repsRightText());
                }
            } catch (IllegalArgumentException e) {
                return null;
            }
        }
        // The two shapes are mutually exclusive going forward: a per-side set must not also keep a
        // combined `reps`, because SessionExercise.totalRepsOf takes the per-side branch whenever a
        // side is present, so the combined number would silently stop counting.
        //
        // The other direction only PRESERVES. A non-per-side set keeps whatever sides are already
        // stored instead of having them overwritten with null - normally they are null anyway, and
        // if they are not, they are somebody's recorded repetitions. Nothing gets discarded here
        // just because this screen did not expect to find it (PRODUCT_SPEC section 8).
        return new SetValues(
                weight,
                timed || perSide ? null : reps,
                perSide ? repsLeft : set.values().repsLeft(),
                perSide ? repsRight : set.values().repsRight(),
                timed ? duration : set.values().durationSeconds());
    }

    /**
     * "42," is a valid moment of typing (SetDraft says so), and the user can tap the check without
     * leaving the field, because a button does not take focus in touch mode. Dropping the dangling
     * separator confirms the set instead of failing with a generic error.
     */
    private static String trimSeparator(String text) {
        String trimmed = text == null ? "" : text.trim();
        if (trimmed.matches("\\d{1,6}[,.]")) {
            return trimmed.substring(0, trimmed.length() - 1);
        }
        return trimmed;
    }

    /** Empty fields adopt the suggestion the user was looking at when they confirmed the set. */
    private static SetValues withSuggestion(SetValues typed, SetValues suggestion, SessionExercise exercise) {
        boolean timed = exercise.trackingType().usesDuration() && !exercise.trackingType().usesReps();
        boolean perSide = !timed && exercise.isUnilateral()
                && exercise.sideMode() == SideMode.PER_SIDE;
        Weight weight = typed.weight() != null ? typed.weight() : suggestion.weight();
        Integer reps = typed.reps() != null ? typed.reps() : suggestion.reps();
        Integer duration = typed.durationSeconds() != null
                ? typed.durationSeconds()
                : suggestion.durationSeconds();
        return new SetValues(
                exercise.trackingType().usesWeight() ? weight : null,
                timed || perSide ? null : reps,
                perSide ? sideOrSuggestion(typed.repsLeft(), suggestion.repsLeft(), suggestion) : null,
                perSide ? sideOrSuggestion(typed.repsRight(), suggestion.repsRight(), suggestion) : null,
                timed ? duration : null);
    }

    /**
     * One side's repetitions: what was typed, else that side of the suggestion, else the combined
     * suggestion - on a unilateral exercise "10 reps" has always meant 10 per side
     * (PRODUCT_SPEC 6.4), so offering it for each side repeats a number the user is looking at
     * rather than inventing one.
     */
    private static Integer sideOrSuggestion(Integer typed, Integer suggestedSide,
                                            SetValues suggestion) {
        if (typed != null) {
            return typed;
        }
        return suggestedSide != null ? suggestedSide : suggestion.reps();
    }

    private void onActionFailed(Throwable error) {
        events.setValue(new Event<>(SessionEvent.ACTION_FAILED));
    }

    private void noop() {
        // The screen re-renders from the database; there is nothing to do on success.
    }
}
