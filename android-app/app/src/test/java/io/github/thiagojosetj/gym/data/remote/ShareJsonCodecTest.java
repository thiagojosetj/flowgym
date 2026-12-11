package io.github.thiagojosetj.gym.data.remote;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.fail;

import org.json.JSONException;
import org.json.JSONObject;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;

import java.util.Arrays;
import java.util.Collections;

import io.github.thiagojosetj.gym.domain.model.Laterality;
import io.github.thiagojosetj.gym.domain.model.LoadBasis;
import io.github.thiagojosetj.gym.domain.model.SideMode;
import io.github.thiagojosetj.gym.domain.model.TrackingType;
import io.github.thiagojosetj.gym.domain.routine.RoutineKind;
import io.github.thiagojosetj.gym.domain.sharing.SharedExerciseSpec;
import io.github.thiagojosetj.gym.domain.sharing.SharedGroupSnapshot;
import io.github.thiagojosetj.gym.domain.sharing.SharedRoutineSlotSnapshot;
import io.github.thiagojosetj.gym.domain.sharing.SharedRoutineSnapshot;
import io.github.thiagojosetj.gym.domain.sharing.SharedSetSnapshot;
import io.github.thiagojosetj.gym.domain.sharing.SharedTemplateExerciseSnapshot;
import io.github.thiagojosetj.gym.domain.sharing.SharedTemplateSnapshot;
import io.github.thiagojosetj.gym.testutil.TestGymApplication;

@RunWith(RobolectricTestRunner.class)
@Config(application = TestGymApplication.class, qualifiers = "pt-rBR-w411dp-h891dp")
public class ShareJsonCodecTest {

    @Test
    public void roundTripsValidTemplateAndRoutineSnapshots() throws Exception {
        SharedTemplateSnapshot tpl = sampleTemplate();
        JSONObject encodedTpl = ShareJsonCodec.encodeTemplate(tpl);
        SharedTemplateSnapshot decodedTpl = ShareJsonCodec.decodeTemplate(encodedTpl);
        assertEquals("Push A", decodedTpl.name());
        assertEquals(1, decodedTpl.groups().size());
        assertEquals("A", decodedTpl.groups().get(0).label());
        assertEquals(Integer.valueOf(8), decodedTpl.exercises().get(0).sets().get(0).targetRepsMin());

        SharedRoutineSnapshot routine = new SharedRoutineSnapshot(
                "r-1",
                "Upper / Lower",
                RoutineKind.CYCLE,
                Arrays.asList(
                        new SharedRoutineSlotSnapshot(0, 0, "Upper"),
                        new SharedRoutineSlotSnapshot(1, null, "Descanso")),
                Collections.singletonList(tpl));
        JSONObject encodedRoutine = ShareJsonCodec.encodeRoutine(routine);
        SharedRoutineSnapshot decodedRoutine = ShareJsonCodec.decodeRoutine(encodedRoutine);
        assertEquals("Upper / Lower", decodedRoutine.name());
        assertEquals(RoutineKind.CYCLE, decodedRoutine.kind());
        assertEquals(2, decodedRoutine.slots().size());
    }

    @Test
    public void rejectsNullOrNonStringRequiredFieldsAndInvalidDomainConstraints() throws Exception {
        JSONObject nullName = ShareJsonCodec.encodeTemplate(sampleTemplate());
        nullName.put("name", JSONObject.NULL);
        expectJsonException(() -> ShareJsonCodec.decodeTemplate(nullName));

        JSONObject numericLabel = ShareJsonCodec.encodeTemplate(sampleTemplate());
        numericLabel.getJSONArray("groups").getJSONObject(0).put("label", 123);
        expectJsonException(() -> ShareJsonCodec.decodeTemplate(numericLabel));

        JSONObject badEnum = ShareJsonCodec.encodeTemplate(sampleTemplate());
        badEnum.getJSONArray("exercises").getJSONObject(0).put("sideMode", "BOGUS_MODE");
        try {
            ShareJsonCodec.decodeTemplate(badEnum);
            fail("Expected IllegalArgumentException for unknown enum");
        } catch (IllegalArgumentException expected) {
            // Expected enum failure.
        }

        JSONObject invertedReps = ShareJsonCodec.encodeTemplate(sampleTemplate());
        JSONObject setJson = invertedReps.getJSONArray("exercises").getJSONObject(0)
                .getJSONArray("sets").getJSONObject(0);
        setJson.put("targetRepsMin", 12);
        setJson.put("targetRepsMax", 8);
        try {
            ShareJsonCodec.decodeTemplate(invertedReps);
            fail("Expected IllegalArgumentException for inverted rep range");
        } catch (IllegalArgumentException expected) {
            // Expected domain invariant failure.
        }
    }

    @FunctionalInterface
    private interface ThrowingAction {
        void run() throws Exception;
    }

    private static void expectJsonException(ThrowingAction action) throws Exception {
        try {
            action.run();
            fail("Expected JSONException");
        } catch (JSONException expected) {
            // Expected JSON rejection.
        }
    }

    private static SharedTemplateSnapshot sampleTemplate() {
        SharedExerciseSpec bench = new SharedExerciseSpec(
                "barbell_bench_press",
                "Supino reto",
                TrackingType.WEIGHT_REPS,
                LoadBasis.TOTAL,
                1,
                Laterality.BILATERAL,
                Collections.singletonList("chest.middle"),
                Collections.emptyList(),
                Collections.singletonList("barbell"),
                null, null, null, null);
        return new SharedTemplateSnapshot(
                "tpl-1",
                "Push A",
                "Treino base",
                null,
                Collections.singletonList(new SharedGroupSnapshot("A", "SS", 90, 0)),
                Collections.singletonList(new SharedTemplateExerciseSnapshot(
                        0, 0, 90, null, SideMode.COMBINED, null, bench,
                        Collections.singletonList(new SharedSetSnapshot(0, 8, 10, 60_000L, null, 90, null)))));
    }
}
