package io.github.thiagojosetj.gym.ui.common;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotEquals;
import static org.junit.Assert.assertTrue;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.drawable.Drawable;
import android.view.ContextThemeWrapper;
import android.view.View;

import androidx.appcompat.content.res.AppCompatResources;
import androidx.test.core.app.ApplicationProvider;
import androidx.test.ext.junit.runners.AndroidJUnit4;

import org.json.JSONArray;
import org.json.JSONObject;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.GraphicsMode;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import io.github.thiagojosetj.gym.R;
import io.github.thiagojosetj.gym.data.seed.CatalogSeeder;
import io.github.thiagojosetj.gym.testutil.TestGymApplication;

/**
 * Renders the anatomical silhouettes and all 51 muscle drawables through the real Android
 * VectorDrawable + {@link MuscleMapView} pipeline under {@link GraphicsMode.Mode#NATIVE}.
 *
 * <p>Catches defects invisible to resource-ID checks: invisible front/back cues when tinting a
 * white drawable, unilateral chest highlights, clipped edges, or missing dark-mode tinting.
 */
@RunWith(AndroidJUnit4.class)
@Config(application = TestGymApplication.class, qualifiers = "pt-rBR-w411dp-h891dp")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public class MuscleArtRenderTest {

    private static final int LIGHT_SURFACE = 0xFFFBFBFD;
    private static final int DARK_SURFACE = 0xFF1B211F;
    private static final int LIGHT_PRIMARY = 0xFF006B5A;
    private static final int DARK_PRIMARY = 0xFF82D5BF;
    private static final int FIG_W = 100;
    private static final int FIG_H = 240;

    @Test
    public void rendersEveryMuscleWithThemeTintAndVisibleFrontBackDistinction() throws Exception {
        Context lightCtx = themedContext();
        List<String> codes = catalogueMuscleCodes();

        Bitmap frontBody = renderBodyOnly(lightCtx, MuscleArt.Side.FRONT.body);
        Bitmap backBody = renderBodyOnly(lightCtx, MuscleArt.Side.BACK.body);
        assertFalse("frente e costas devem renderizar linhas distintas",
                Arrays.equals(pixelsOf(frontBody), pixelsOf(backBody)));

        // Verify all 51 muscles render primary-tinted pixels and generate visual inspection sheet.
        List<Bitmap> rendered = new ArrayList<>();
        List<String> labels = new ArrayList<>();
        rendered.add(frontBody);
        labels.add("silhueta.front");
        rendered.add(backBody);
        labels.add("silhueta.back");

        for (String code : codes) {
            Bitmap bmp = renderMuscle(lightCtx, code, LIGHT_SURFACE);
            int primaryPixels = countTealPixels(bmp);
            assertTrue("região sem pixels visíveis em " + code + ": " + primaryPixels,
                    primaryPixels >= 12);
            rendered.add(bmp);
            labels.add(code);
        }

        // Bilateral muscles must light both left and right halves symmetrically (catching chest
        // previously drawn with paired=False).
        String[] bilateral = {
                "chest", "chest.upper", "chest.middle", "chest.lower",
                "abs.rectus", "back.lats", "quads", "glutes", "biceps", "calves"
        };
        for (String code : bilateral) {
            Bitmap bmp = renderMuscle(lightCtx, code, LIGHT_SURFACE);
            int left = countTealPixelsInHalf(bmp, true);
            int right = countTealPixelsInHalf(bmp, false);
            assertTrue("metade esquerda vazia em " + code + " (L=" + left + ", R=" + right + ")",
                    left >= 10);
            assertTrue("metade direita vazia em " + code + " (L=" + left + ", R=" + right + ")",
                    right >= 10);
            int diff = Math.abs(left - right);
            int maxAllowed = Math.max(4, Math.max(left, right) / 5);
            assertTrue("assimetria excessiva em " + code + " (L=" + left + ", R=" + right + ")",
                    diff <= maxAllowed);
        }

        writeContactSheet(rendered, labels);

        assertTrue("silhueta no tema claro usa primaria clara",
                countColorClose(renderMuscle(lightCtx, "chest.upper", LIGHT_SURFACE),
                        LIGHT_PRIMARY) > 20);

        // Dark mode must tint body and primary region cleanly without colliding with light palette.
        RuntimeEnvironment.setQualifiers("+night");
        Context darkCtx = themedContext();
        Bitmap darkChest = renderMuscle(darkCtx, "chest.upper", DARK_SURFACE);
        assertTrue("destaque no tema escuro ausente",
                countColorClose(darkChest, DARK_PRIMARY) > 20);
        assertNotEquals(LIGHT_PRIMARY, DARK_PRIMARY);
    }

    private static Context themedContext() {
        return new ContextThemeWrapper(ApplicationProvider.getApplicationContext(),
                R.style.Theme_Gym);
    }

    private static Bitmap renderMuscle(Context context, String code, int bg) {
        MuscleMapView view = new MuscleMapView(context);
        view.setMuscle(code);
        view.measure(View.MeasureSpec.makeMeasureSpec(FIG_W, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(FIG_H, View.MeasureSpec.EXACTLY));
        view.layout(0, 0, FIG_W, FIG_H);

        Bitmap bitmap = Bitmap.createBitmap(FIG_W, FIG_H, Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(bitmap);
        canvas.drawColor(bg);
        view.draw(canvas);
        return bitmap;
    }

    private static Bitmap renderBodyOnly(Context context, int drawableRes) {
        Bitmap bitmap = Bitmap.createBitmap(FIG_W, FIG_H, Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(bitmap);
        canvas.drawColor(LIGHT_SURFACE);
        Drawable d = AppCompatResources.getDrawable(context, drawableRes);
        if (d != null) {
            Drawable copy = d.mutate();
            copy.setTint(0xFF3F4946);
            copy.setBounds(0, 0, FIG_W, FIG_H);
            copy.draw(canvas);
        }
        return bitmap;
    }

    private static int countTealPixels(Bitmap bitmap) {
        return countTealPixelsInRange(bitmap, 0, bitmap.getWidth());
    }

    private static int countTealPixelsInHalf(Bitmap bitmap, boolean left) {
        int mid = bitmap.getWidth() / 2;
        return left
                ? countTealPixelsInRange(bitmap, 0, mid)
                : countTealPixelsInRange(bitmap, mid, bitmap.getWidth());
    }

    private static int countTealPixelsInRange(Bitmap bitmap, int xStart, int xEnd) {
        int count = 0;
        for (int y = 0; y < bitmap.getHeight(); y++) {
            for (int x = xStart; x < xEnd; x++) {
                int px = bitmap.getPixel(x, y);
                // Brand teal has strong green/blue over red (0x006B5A), unlike neutral gray tint.
                if (Color.green(px) - Color.red(px) >= 45) {
                    count++;
                }
            }
        }
        return count;
    }

    private static int countColorClose(Bitmap bitmap, int targetColor) {
        int tr = Color.red(targetColor);
        int tg = Color.green(targetColor);
        int tb = Color.blue(targetColor);
        int count = 0;
        for (int y = 0; y < bitmap.getHeight(); y++) {
            for (int x = 0; x < bitmap.getWidth(); x++) {
                int px = bitmap.getPixel(x, y);
                int dr = Math.abs(Color.red(px) - tr);
                int dg = Math.abs(Color.green(px) - tg);
                int db = Math.abs(Color.blue(px) - tb);
                if (dr + dg + db <= 45) {
                    count++;
                }
            }
        }
        return count;
    }

    private static int[] pixelsOf(Bitmap bitmap) {
        int[] pixels = new int[bitmap.getWidth() * bitmap.getHeight()];
        bitmap.getPixels(pixels, 0, bitmap.getWidth(), 0, 0,
                bitmap.getWidth(), bitmap.getHeight());
        return pixels;
    }

    private static void writeContactSheet(List<Bitmap> figures, List<String> labels) {
        try {
            File dir = new File("build/muscle-previews");
            if (!dir.isDirectory() && !dir.mkdirs()) {
                return;
            }
            int cols = 8;
            int rows = (figures.size() + cols - 1) / cols;
            int cellW = 140;
            int cellH = 276;
            Bitmap sheet = Bitmap.createBitmap(cols * cellW, rows * cellH, Bitmap.Config.ARGB_8888);
            Canvas canvas = new Canvas(sheet);
            canvas.drawColor(LIGHT_SURFACE);
            Paint textPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
            textPaint.setColor(0xFF222222);
            textPaint.setTextSize(11f);
            textPaint.setTextAlign(Paint.Align.CENTER);

            for (int i = 0; i < figures.size(); i++) {
                int r = i / cols;
                int c = i % cols;
                int x = c * cellW + (cellW - FIG_W) / 2;
                int y = r * cellH + 8;
                canvas.drawBitmap(figures.get(i), x, y, null);
                canvas.drawText(labels.get(i), c * cellW + cellW / 2f, r * cellH + FIG_H + 24,
                        textPaint);
            }
            try (FileOutputStream out = new FileOutputStream(new File(dir, "musclemap-sheet.png"))) {
                sheet.compress(Bitmap.CompressFormat.PNG, 100, out);
            }
        } catch (Exception ignored) {
            // Preview sheet is a diagnostic artifact only.
        }
    }

    private static List<String> catalogueMuscleCodes() throws Exception {
        Context context = ApplicationProvider.getApplicationContext();
        String json;
        try (InputStream in = context.getAssets().open(CatalogSeeder.ASSET_PATH);
             ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            byte[] buffer = new byte[8192];
            for (int read; (read = in.read(buffer)) != -1; ) {
                out.write(buffer, 0, read);
            }
            json = out.toString(StandardCharsets.UTF_8);
        }
        JSONArray groups = new JSONObject(json).getJSONArray("muscles");
        List<String> codes = new ArrayList<>();
        for (int i = 0; i < groups.length(); i++) {
            JSONObject group = groups.getJSONObject(i);
            codes.add(group.getString("code"));
            JSONArray subs = group.optJSONArray("subgroups");
            for (int j = 0; subs != null && j < subs.length(); j++) {
                codes.add(subs.getJSONObject(j).getString("code"));
            }
        }
        return codes;
    }
}
