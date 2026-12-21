package io.github.thiagojosetj.gym.domain.achievement;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertThrows;
import static org.junit.Assert.assertTrue;

import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.junit.Test;

import io.github.thiagojosetj.gym.domain.achievement.AchievementEngine.Rule;
import io.github.thiagojosetj.gym.domain.achievement.AchievementEngine.Session;
import io.github.thiagojosetj.gym.domain.achievement.AchievementEngine.Tier;

public class AchievementEngineTest {
    private static Session session(String id, long end, String day, long sets, long volume,
                                   boolean planned, int prs, Map<String, Long> loads) {
        return new Session(id, end, day, sets, volume, planned, prs, loads);
    }

    @Test public void thresholdsUseChronologicalCrossingsAndNeverRepeatUnlocks() {
        List<Rule> rules = Arrays.asList(new Rule("sessions", "SESSION_COUNT", null),
                new Rule("days", "TRAINING_DAYS", null), new Rule("planned", "PLANNED_COUNT", null),
                new Rule("sets", "WORKING_SETS", null), new Rule("volume", "VOLUME_G", null),
                new Rule("prs", "PR_COUNT", null));
        List<Tier> tiers = Arrays.asList(new Tier("first", "sessions", 1),
                new Tier("second", "sessions", 2), new Tier("sets-tier", "sets", 5));
        List<Session> sessions = Arrays.asList(
                session("c", 20, "2026-09-22", 3, 300, true, 2, null),
                session("b", 10, "2026-09-21", 2, 200, false, 1, null),
                session("a", 10, "2026-09-21", 1, 100, true, 0, null),
                session("empty", 5, "2026-09-20", 0, 999, true, 9, null));
        AchievementEngine.Result result = AchievementEngine.evaluate(rules, tiers, sessions,
                Collections.singleton("first"));
        assertEquals(Long.valueOf(3), result.progress().get("sessions"));
        assertEquals(Long.valueOf(2), result.progress().get("days"));
        assertEquals(Long.valueOf(2), result.progress().get("planned"));
        assertEquals(Long.valueOf(6), result.progress().get("sets"));
        assertEquals(Long.valueOf(600), result.progress().get("volume"));
        assertEquals(Long.valueOf(3), result.progress().get("prs"));
        assertEquals(Arrays.asList(new AchievementEngine.Unlock("second", "b", 10),
                new AchievementEngine.Unlock("sets-tier", "c", 20)), result.newlyUnlocked());
        assertTrue(AchievementEngine.evaluate(rules, tiers, Collections.emptyList(),
                Collections.singleton("first")).newlyUnlocked().isEmpty());
        assertThrows(UnsupportedOperationException.class, () -> result.progress().clear());
        assertThrows(UnsupportedOperationException.class, () -> result.newlyUnlocked().clear());
    }

    @Test public void loadIsExerciseSpecificAndTotalsSaturate() {
        Map<String, Long> loads = new HashMap<>();
        loads.put("bench", 50_000L);
        Session first = session("a", 1, "2026-09-21", Long.MAX_VALUE, Long.MAX_VALUE,
                false, 0, loads);
        loads.put("bench", 100_000L);
        AchievementEngine.Result result = AchievementEngine.evaluate(Arrays.asList(
                new Rule("bench", "MAX_LOAD_G", "bench"), new Rule("other", "MAX_LOAD_G", "other"),
                new Rule("volume", "VOLUME_G", null), new Rule("sets", "WORKING_SETS", null)),
                Arrays.asList(new Tier("bench-tier", "bench", 60_000), new Tier("other-tier", "other", 1)),
                Arrays.asList(first, session("b", 2, "2026-09-22", 1, 1, false, 0, null)),
                Collections.emptySet());
        assertEquals(Long.valueOf(50_000), result.progress().get("bench"));
        assertEquals(Long.valueOf(0), result.progress().get("other"));
        assertEquals(Long.valueOf(Long.MAX_VALUE), result.progress().get("volume"));
        assertEquals(Long.valueOf(Long.MAX_VALUE), result.progress().get("sets"));
        assertTrue(result.newlyUnlocked().isEmpty());
        assertThrows(UnsupportedOperationException.class, () -> first.maxTotalLoadByExercise().clear());
    }
}
