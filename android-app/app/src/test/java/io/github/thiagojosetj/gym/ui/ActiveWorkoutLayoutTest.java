package io.github.thiagojosetj.gym.ui;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import android.content.Context;
import android.content.res.Configuration;
import android.graphics.Rect;
import android.view.ContextThemeWrapper;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import androidx.test.core.app.ApplicationProvider;
import androidx.test.ext.junit.runners.AndroidJUnit4;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.annotation.Config;

import io.github.thiagojosetj.gym.R;
import io.github.thiagojosetj.gym.testutil.TestGymApplication;

/** Measures the real workout layout at narrow width and with enlarged text. */
@RunWith(AndroidJUnit4.class)
@org.robolectric.annotation.GraphicsMode(org.robolectric.annotation.GraphicsMode.Mode.NATIVE)
@Config(application = TestGymApplication.class, qualifiers = "pt-rBR-w360dp-h640dp")
public class ActiveWorkoutLayoutTest {

    @Test
    public void restActionsFitAndLeaveRoomForTheWorkoutAtLargeTextSize() {
        checkLayout(360, 520);
    }

    @Test
    public void restActionsFitInLandscapeAtLargeTextSize() {
        checkLayout(640, 264);
    }

    @Test
    public void restAndTimerAreReachableWithTheKeyboardOpen() {
        checkLayout(360, 245);
    }

    @Test
    public void restAndTimerRemainLegibleOnSmallScreens() {
        checkLayout(320, 460);
    }

    @Test
    public void keyboardAndLargestSettingsKeepMaximumRestAndActionsReachable() {
        checkLayout(320, 190, "1:00:00", true);
        checkLayout(320, 190, "59:59", true);
        checkLayout(360, 245, "1:00:00", true);
        for (int height : new int[] {287, 288, 320, 360, 383, 384, 480, 620, 820}) {
            checkLayout(320, height, "1:00:00", true);
            checkLayout(320, height, "59:59", true);
        }
    }

    private void checkLayout(int widthDp, int heightDp) {
        checkLayout(widthDp, heightDp, "1:30", false);
    }

    private void checkLayout(int widthDp, int heightDp, String remainingTime, boolean large) {
        Context app = ApplicationProvider.getApplicationContext();
        Configuration config = new Configuration(app.getResources().getConfiguration());
        config.fontScale = 2f;
        config.screenWidthDp = widthDp;
        config.screenHeightDp = heightDp;
        config.orientation = widthDp > heightDp
                ? Configuration.ORIENTATION_LANDSCAPE : Configuration.ORIENTATION_PORTRAIT;
        Context context = new ContextThemeWrapper(app.createConfigurationContext(config),
                R.style.Theme_Gym);
        if (large) context.getTheme().applyStyle(R.style.ThemeOverlay_Gym_Large, true);
        ViewGroup root = (ViewGroup) LayoutInflater.from(context)
                .inflate(R.layout.fragment_active_session, null);
        ((TextView) root.findViewById(R.id.session_name)).setText("Treino A");
        ((TextView) root.findViewById(R.id.elapsed)).setText("1:23:45");
        ((TextView) root.findViewById(R.id.progress)).setText("3 de 12 séries");
        ((TextView) root.findViewById(R.id.compact_elapsed)).setText("1:23:45");
        ((TextView) root.findViewById(R.id.compact_progress)).setText("3/12");
        ((TextView) root.findViewById(R.id.rest_remaining)).setText(remainingTime);
        if (large) {
            root.findViewById(R.id.paused_label).setVisibility(View.VISIBLE);
            ((TextView) root.findViewById(R.id.button_pause)).setText(R.string.session_resume);
        }
        root.findViewById(R.id.rest_container).setVisibility(View.VISIBLE);

        int width = dp(context, widthDp);
        int height = dp(context, heightDp);
        root.measure(View.MeasureSpec.makeMeasureSpec(width, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(height, View.MeasureSpec.EXACTLY));
        root.layout(0, 0, width, height);

        TextView remaining = root.findViewById(R.id.rest_remaining);
        boolean compact = root.findViewById(R.id.compact_header).getVisibility() == View.VISIBLE;
        TextView elapsed = root.findViewById(compact ? R.id.compact_elapsed : R.id.elapsed);
        for (TextView clock : new TextView[] {remaining, elapsed}) {
            int needed = (int) Math.ceil(clock.getPaint().measureText(clock.getText().toString()));
            assertTrue("timer squeezed to " + clock.getWidth() + " px, needs " + needed,
                    clock.getWidth() >= needed && clock.getLineCount() == 1);
        }
        int[] ids = {compact ? R.id.compact_pause : R.id.button_pause,
                compact ? R.id.compact_finish : R.id.button_finish,
                R.id.rest_minus, R.id.rest_plus_15, R.id.rest_plus_30, R.id.rest_skip};
        Rect bounds = new Rect(0, 0, width, height);
        java.util.List<Rect> targets = new java.util.ArrayList<>();
        for (TextView clock : new TextView[] {remaining, elapsed}) {
            Rect box = new Rect(0, 0, clock.getWidth(), clock.getHeight());
            root.offsetDescendantRectToMyCoords(clock, box);
            assertTrue("clock clipped: " + box, bounds.contains(box));
            targets.add(box);
        }
        for (int id : ids) {
            View button = root.findViewById(id);
            Rect rect = new Rect(0, 0, button.getWidth(), button.getHeight());
            root.offsetDescendantRectToMyCoords(button, rect);
            assertTrue("touch width: " + rect, rect.width() >= dp(context, 48));
            assertTrue("touch height: " + rect, rect.height() >= dp(context, 48));
            assertTrue("action clipped: " + rect, bounds.contains(rect));
            for (Rect other : targets) {
                assertFalse("overlap: " + other + " / " + rect, Rect.intersects(other, rect));
            }
            if (button instanceof TextView label && label.getText().length() > 0) {
                assertTrue("multiline action " + label.getText(), label.getLineCount() == 1);
                assertTrue("truncated action " + label.getText(), label.getLayout().getEllipsisCount(0) == 0);
            }
            targets.add(rect);
        }
        View list = root.findViewById(R.id.list);
        int usable = list.getHeight() - list.getPaddingTop() - list.getPaddingBottom();
        assertTrue("only " + usable + " px for the workout list", usable >= dp(context, 48));

        if (heightDp == 190) {
            View skip = root.findViewById(R.id.rest_skip);
            assertTrue(context.getString(R.string.session_rest_skip).contentEquals(skip.getContentDescription()));
            root.measure(View.MeasureSpec.makeMeasureSpec(width, View.MeasureSpec.EXACTLY),
                    View.MeasureSpec.makeMeasureSpec(dp(context, 820), View.MeasureSpec.EXACTLY));
            root.layout(0, 0, width, dp(context, 820));
            assertTrue(root.findViewById(R.id.session_header).getVisibility() == View.VISIBLE);
            assertTrue(root.findViewById(R.id.compact_header).getVisibility() == View.GONE);
            for (int id : new int[] {R.id.elapsed, R.id.paused_label, R.id.progress, R.id.rest_remaining}) {
                TextView text = root.findViewById(id);
                assertTrue("a status wrapped after closing the keyboard: " + text.getText(),
                        text.getLineCount() == 1 && text.getWidth() > 0);
            }
            assertTrue(root.findViewById(R.id.rest_title).getVisibility() == View.VISIBLE);
            assertTrue(context.getString(R.string.session_rest_skip).contentEquals(((TextView) skip).getText()));
        }
    }

    private static int dp(Context context, int value) {
        return Math.round(value * context.getResources().getDisplayMetrics().density);
    }
}
