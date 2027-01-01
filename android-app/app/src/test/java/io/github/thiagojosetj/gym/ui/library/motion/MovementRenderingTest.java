package io.github.thiagojosetj.gym.ui.library.motion;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.view.View;

import androidx.core.graphics.ColorUtils;
import androidx.test.core.app.ApplicationProvider;
import androidx.test.ext.junit.runners.AndroidJUnit4;

import org.json.JSONArray;
import org.json.JSONObject;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.GraphicsMode;

import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.HashSet;
import java.util.Set;

/** Render through Android's native graphics stack, including reusing a view for another code. */
@RunWith(AndroidJUnit4.class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "pt-rBR-mdpi")
public class MovementRenderingTest {
    private final Context context = ApplicationProvider.getApplicationContext();

    @Test
    public void everyCatalogItemHasTwoDifferentLabeledFramesWithRoomAtEveryEdge() throws Exception {
        JSONArray exercises;
        try (InputStream json = context.getAssets().open("catalog/catalog.json")) {
            exercises = new JSONObject(new String(json.readAllBytes(), StandardCharsets.UTF_8))
                    .getJSONArray("exercises");
        }
        assertEquals(81, exercises.length());
        MotionView a = new MotionView(context, null);
        MotionView b = new MotionView(context, null);
        Set<String> pairs = new HashSet<>();
        for (int i = 0; i < exercises.length(); i++) {
            String code = exercises.getJSONObject(i).getString("code");
            Movement movement = Movement.lookup(code);
            assertNotNull(code, movement);
            assertEquals(code, "motion_" + code,
                    context.getResources().getResourceEntryName(movement.labels()));
            String[] labels = context.getResources().getStringArray(movement.labels());
            assertEquals(2, labels.length);
            assertTrue(code, MotionView.bind(code, a, b));
            assertEquals(code, labels[0], a.caption());
            assertEquals(code, labels[1], b.caption());
            assertNotEquals(code, a.caption(), b.caption());
            assertFalse(code, labels[0].trim().isEmpty() || labels[1].trim().isEmpty());
            int first = render(a, code, 128);
            int second = render(b, code, 128);
            assertNotEquals(code, first, second);
            assertTrue("Duplicate pair for " + code, pairs.add(first + "/" + second));
        }
    }

    @Test
    @Config(qualifiers = "pt-rBR-night-mdpi")
    public void darkThemeAndLargePanelRetainContrastAndBothPositions() {
        MotionView a = new MotionView(context, null);
        MotionView b = new MotionView(context, null);
        assertTrue(MotionView.bind("plank", a, b));
        assertNotEquals(render(a, "plank", 392), render(b, "plank", 392));
        assertEquals(252, a.getMeasuredHeight());
    }

    @Test
    public void overheadPerspectiveIsIdentifiedOnBothPanelsAndResetsWithTheExercise() {
        MotionView a = new MotionView(context, null);
        MotionView b = new MotionView(context, null);
        for (String code : new String[]{"close_grip_bench_press", "dumbbell_fly", "incline_dumbbell_fly"}) {
            assertTrue(MotionView.bind(code, a, b));
            assertTrue(a.viewedFromAbove());
            assertTrue(b.viewedFromAbove());
            assertTrue(MotionView.bind("dumbbell_bench_press", a, b));
            assertFalse(a.viewedFromAbove());
            assertFalse(b.viewedFromAbove());
        }
    }

    @Test
    public void noMatchClearsBothPreviousImagesAndLabels() {
        MotionView a = new MotionView(context, null);
        MotionView b = new MotionView(context, null);
        for (String invalid : new String[]{null, "", "Plank", "custom", "Supino reto com barra"}) {
            assertTrue(MotionView.bind("plank", a, b));
            assertFalse(MotionView.bind(invalid, a, b));
            for (MotionView view : new MotionView[]{a, b}) {
                assertNull(view.caption());
                Bitmap bitmap = draw(view, 128);
                assertEquals(0, bitmap.getPixel(64, 64));
                bitmap.recycle();
            }
        }
    }

    private int render(MotionView view, String code, int width) {
        Bitmap bitmap = draw(view, width);
        int height = bitmap.getHeight();
        int[] pixels = new int[width * height];
        bitmap.getPixels(pixels, 0, width, 0, 0, width, height);
        bitmap.recycle();
        int surface = pixels[width / 2];
        assertTrue(code, ColorUtils.calculateContrast(Diagram.INK, surface) >= 4.5);
        int count = 0;
        for (int i = 0; i < pixels.length; i++) {
            if (pixels[i] != Diagram.INK && pixels[i] != Diagram.TEAL && pixels[i] != Diagram.PAD) continue;
            int x = i % width, y = i / width;
            assertTrue(code, x > 3 && x < width - 4 && y > 3 && y < height - 4);
            count++;
        }
        assertTrue(code, count > 60);
        return Arrays.hashCode(pixels);
    }

    private static Bitmap draw(MotionView view, int width) {
        view.measure(View.MeasureSpec.makeMeasureSpec(width, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED));
        int height = view.getMeasuredHeight();
        view.layout(0, 0, width, height);
        Bitmap image = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888);
        view.draw(new Canvas(image));
        return image;
    }
}
