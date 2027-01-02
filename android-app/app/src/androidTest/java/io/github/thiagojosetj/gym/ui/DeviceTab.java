package io.github.thiagojosetj.gym.ui;

import static androidx.test.espresso.Espresso.onView;
import static androidx.test.espresso.action.ViewActions.click;
import static androidx.test.espresso.assertion.ViewAssertions.matches;
import static androidx.test.espresso.matcher.ViewMatchers.isAssignableFrom;
import static androidx.test.espresso.matcher.ViewMatchers.isSelected;
import static androidx.test.espresso.matcher.ViewMatchers.withId;

import android.graphics.Rect;
import android.os.SystemClock;
import android.view.View;

import androidx.annotation.IdRes;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.test.espresso.UiController;
import androidx.test.espresso.ViewAction;

import org.hamcrest.Matcher;

/** Synchronize with the first window layout before sending one real Espresso tap. */
final class DeviceTab implements ViewAction {
    private DeviceTab() {}

    static void open(@IdRes int tab) {
        onView(withId(tab)).perform(new DeviceTab(), click()).check(matches(isSelected()));
    }

    @Override public Matcher<View> getConstraints() {
        return isAssignableFrom(View.class);
    }

    @Override public String getDescription() {
        return "wait for a focused window and a stable, unobstructed bottom tab";
    }

    @Override public void perform(UiController controller, View tab) {
        long deadline = SystemClock.uptimeMillis() + 10_000;
        Rect previous = new Rect();
        Rect current = new Rect();
        while (SystemClock.uptimeMillis() < deadline) {
            WindowInsetsCompat insets = ViewCompat.getRootWindowInsets(tab);
            if (tab.hasWindowFocus() && tab.isEnabled() && tab.isClickable() && tab.isShown()
                    && tab.isLaidOut() && !tab.isLayoutRequested() && !tab.getRootView().isLayoutRequested()
                    && insets != null && !insets.isVisible(WindowInsetsCompat.Type.ime())
                    && tab.getGlobalVisibleRect(current)
                    && current.width() == tab.getWidth() && current.height() == tab.getHeight()) {
                if (current.equals(previous)) return;
                previous.set(current);
            } else {
                previous.setEmpty();
            }
            // Keep dispatching UI work between measurements. Never retry the tap.
            controller.loopMainThreadForAtLeast(32);
        }
        throw new AssertionError("Bottom tab did not settle before the tap");
    }
}
