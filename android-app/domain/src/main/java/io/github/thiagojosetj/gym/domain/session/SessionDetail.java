package io.github.thiagojosetj.gym.domain.session;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import io.github.thiagojosetj.gym.domain.achievement.UnlockedBadge;
import io.github.thiagojosetj.gym.domain.progress.PersonalRecordEntry;

/**
 * Everything the screen of one finished session shows (PRODUCT_SPEC HIS-01, HIS-03 and HIS-04),
 * built only from what that session itself stored.
 *
 * <p>Every exercise, set and planned value comes from the snapshot the session took when it
 * started, never from the template as it stands today: editing a workout must not rewrite what
 * happened last Tuesday (PRODUCT_SPEC section 2.3, docs/DATABASE.md section 4).
 *
 * <p>This is loaded once rather than observed, because a finished session cannot change - there is
 * no later value to wait for. That also removes a whole class of bug: nothing here can be rendered
 * half-built while a second query is still on its way.
 *
 * @param rating          the 1-5 rating the person gave, or null when they gave none. Null is not
 *                        zero
 * @param comparison      the previous session of the same workout, or null when this was the first
 *                        time that workout was performed
 * @param achievedRecords non-baseline personal records broken in this session (PRODUCT_SPEC §10)
 */
public record SessionDetail(
        ActiveSession session,
        SessionSummary summary,
        String localDate,
        String timeZone,
        Integer rating,
        List<SessionExerciseSummary> exercises,
        SessionComparison comparison,
        List<PersonalRecordEntry> achievedRecords) {

    public SessionDetail {
        exercises = exercises == null
                ? Collections.emptyList()
                : Collections.unmodifiableList(new ArrayList<>(exercises));
        achievedRecords = achievedRecords == null
                ? Collections.emptyList()
                : Collections.unmodifiableList(new ArrayList<>(achievedRecords));
    }

    /** Backwards-compatible constructor without PR achievements. */
    public SessionDetail(
            ActiveSession session,
            SessionSummary summary,
            String localDate,
            String timeZone,
            Integer rating,
            List<SessionExerciseSummary> exercises,
            SessionComparison comparison) {
        this(session, summary, localDate, timeZone, rating, exercises, comparison,
                Collections.emptyList());
    }

    /**
     * @param previous          summary of the previous session of the same workout, or null
     * @param previousExercises that session's exercises, for the exercise-by-exercise comparison
     *                          (HIS-04). Null asks for the totals only, which is all a caller that
     *                          did not load the earlier session in full can honestly provide
     * @param previousStartedAt when that session started; ignored when {@code previous} is null
     * @param previousTimeZone  the zone THAT session was performed in, which is not necessarily
     *                          this one's: the same person can perform the same workout either side
     *                          of a flight, and the day each one belongs to is decided where it
     *                          happened
     */
    public static SessionDetail of(ActiveSession session, String localDate, String timeZone,
                                   Integer rating, SessionSummary previous,
                                   List<SessionExercise> previousExercises,
                                   long previousStartedAt, String previousTimeZone) {
        return of(session, localDate, timeZone, rating, previous, previousExercises,
                previousStartedAt, previousTimeZone, Collections.emptyList());
    }

    public static SessionDetail of(ActiveSession session, String localDate, String timeZone,
                                   Integer rating, SessionSummary previous,
                                   List<SessionExercise> previousExercises,
                                   long previousStartedAt, String previousTimeZone,
                                   List<PersonalRecordEntry> achievedRecords) {
        return of(session, localDate, timeZone, rating, previous, previousExercises,
                previousStartedAt, previousTimeZone, achievedRecords, Collections.emptyList());
    }

    public static SessionDetail of(ActiveSession session, String localDate, String timeZone,
                                   Integer rating, SessionSummary previous,
                                   List<SessionExercise> previousExercises,
                                   long previousStartedAt, String previousTimeZone,
                                   List<PersonalRecordEntry> achievedRecords,
                                   List<UnlockedBadge> unlockedAchievements) {
        SessionClock clock = session.header().clock();
        // A finished session's clock ignores "now" entirely; passing the end instant keeps the call
        // honest if this is ever handed a session that is somehow still running.
        long now = clock.endedAt() == null ? clock.startedAt() : clock.endedAt();
        SessionSummary summary = SessionSummary.of(session, now)
                .withAchievedRecords(achievedRecords)
                .withUnlockedAchievements(unlockedAchievements);
        List<SessionExerciseSummary> rollups = new ArrayList<>(session.exercises().size());
        for (SessionExercise exercise : session.exercises()) {
            rollups.add(SessionExerciseSummary.of(exercise));
        }
        return new SessionDetail(session, summary, localDate, timeZone, rating, rollups,
                SessionComparison.between(summary, session.exercises(), previous,
                        previousExercises, previousStartedAt, previousTimeZone),
                achievedRecords);
    }

    public boolean hasComparison() {
        return comparison != null;
    }

    public boolean hasPersonalRecordForExercise(String exerciseId) {
        if (exerciseId == null) {
            return false;
        }
        for (PersonalRecordEntry entry : achievedRecords) {
            if (exerciseId.equals(entry.exerciseId())) {
                return true;
            }
        }
        return false;
    }

    /**
     * The same session, rated differently (PRODUCT_SPEC HIS-06).
     *
     * <p>Not a breach of the immutability this record exists to protect: the rating is the
     * person's own commentary, not a measurement, and it is the one column a finished session
     * accepts a write to (ADR-0041). Nothing the session recorded is touched.
     */
    public SessionDetail withRating(Integer newRating) {
        return new SessionDetail(session, summary, localDate, timeZone, newRating, exercises,
                comparison, achievedRecords);
    }

    /**
     * The same session with a different note.
     *
     * <p>The note lives on the session header, where it was already carried, rather than being
     * copied onto this record: one fact, one place. Allowed on a finished session for the same
     * reason the rating is - it is what the person wrote, not what the session measured
     * (ADR-0041).
     */
    public SessionDetail withNotes(String newNotes) {
        return new SessionDetail(session.withNotes(newNotes), summary, localDate, timeZone,
                rating, exercises, comparison, achievedRecords);
    }

    /** What the person wrote about this session, or null when they wrote nothing. */
    public String notes() {
        return session.header().notes();
    }
}
