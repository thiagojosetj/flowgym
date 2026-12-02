package io.github.thiagojosetj.gym.ui.sharing;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.view.View;

import androidx.test.core.app.ApplicationProvider;
import androidx.test.ext.junit.runners.AndroidJUnit4;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.GraphicsMode;

import io.github.thiagojosetj.gym.testutil.TestGymApplication;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

/**
 * Verifies real {@link Canvas} rendering of {@link QrCodeView} under {@link GraphicsMode.Mode#NATIVE}
 * (ADR-0047): high-contrast black modules on white background and clean quiet zone along edges.
 */
@RunWith(AndroidJUnit4.class)
@Config(application = TestGymApplication.class, qualifiers = "pt-rBR-w411dp-h891dp")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public class QrCodeRenderTest {

    @Test
    public void drawsHighContrastModulesWithWhiteQuietZoneBorder() {
        Context context = ApplicationProvider.getApplicationContext();
        QrCodeView view = new QrCodeView(context);
        view.setPayload("https://flowgym.app/s/ABCD2345", "Código QR de teste");
        assertNotNull(view.matrix());
        assertEquals("Código QR de teste", view.getContentDescription());

        int sizePx = 280;
        view.measure(
                View.MeasureSpec.makeMeasureSpec(sizePx, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(sizePx, View.MeasureSpec.EXACTLY));
        view.layout(0, 0, sizePx, sizePx);

        Bitmap bitmap = Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(bitmap);
        view.draw(canvas);

        // Quiet zone corners and outer edges must remain white
        assertEquals(Color.WHITE, bitmap.getPixel(0, 0));
        assertEquals(Color.WHITE, bitmap.getPixel(sizePx - 1, 0));
        assertEquals(Color.WHITE, bitmap.getPixel(0, sizePx - 1));
        assertEquals(Color.WHITE, bitmap.getPixel(sizePx - 1, sizePx - 1));

        // Interior must contain both pure black modules and pure white spaces
        int blackPixels = 0;
        int whitePixels = 0;
        for (int y = 0; y < sizePx; y += 2) {
            for (int x = 0; x < sizePx; x += 2) {
                int pixel = bitmap.getPixel(x, y);
                if (pixel == Color.BLACK) {
                    blackPixels++;
                } else if (pixel == Color.WHITE) {
                    whitePixels++;
                }
            }
        }
        assertTrue("Expected dark QR modules", blackPixels > 500);
        assertTrue("Expected white QR background", whitePixels > 500);
        bitmap.recycle();
    }
}
