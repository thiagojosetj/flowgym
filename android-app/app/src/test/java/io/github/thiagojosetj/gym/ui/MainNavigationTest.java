package io.github.thiagojosetj.gym.ui;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import android.os.Build;
import android.view.View;

import androidx.appcompat.app.ActionBar;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.navigation.NavController;
import androidx.navigation.fragment.NavHostFragment;
import androidx.test.core.app.ActivityScenario;
import androidx.test.ext.junit.runners.AndroidJUnit4;

import com.google.android.material.bottomnavigation.BottomNavigationView;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.annotation.Config;

import io.github.thiagojosetj.gym.R;
import io.github.thiagojosetj.gym.testutil.TestGymApplication;

@RunWith(AndroidJUnit4.class)
@Config(sdk = {28, Config.TARGET_SDK}, application = TestGymApplication.class, qualifiers = "pt-rBR-w411dp-h891dp")
public class MainNavigationTest {

    @Test
    public void allMenuTabsKeepTheBottomBarAndSecondaryScreensShowUp() {
        try (ActivityScenario<MainActivity> scenario = ActivityScenario.launch(MainActivity.class)) {
            scenario.onActivity(activity -> {
                BottomNavigationView bar = activity.findViewById(R.id.bottom_nav);
                NavController nav = ((NavHostFragment) activity.getSupportFragmentManager()
                        .findFragmentById(R.id.nav_host)).getNavController();
                View root = activity.findViewById(R.id.root);
                int[] tabs = {R.id.homeFragment, R.id.templateListFragment,
                        R.id.exerciseLibraryFragment, R.id.historyListFragment, R.id.progressFragment};
                for (int tab : tabs) {
                    bar.setSelectedItemId(tab);
                    dispatchIme(root, false);
                    assertEquals(tab, nav.getCurrentDestination().getId());
                    assertEquals(View.VISIBLE, bar.getVisibility());
                    assertFalse(showsUp(activity));
                }

                // The keyboard temporarily hides the bar even on a top-level destination.
                dispatchIme(root, true);
                assertEquals(View.GONE, bar.getVisibility());
                dispatchIme(root, false);
                assertEquals(View.VISIBLE, bar.getVisibility());

                nav.navigate(R.id.action_progress_to_body_weight);
                dispatchIme(root, false);
                assertEquals(R.id.bodyWeightFragment, nav.getCurrentDestination().getId());
                assertEquals(View.GONE, bar.getVisibility());
                assertTrue(showsUp(activity));
                assertTrue(nav.popBackStack());
                dispatchIme(root, false);
                assertEquals(R.id.progressFragment, nav.getCurrentDestination().getId());
                assertEquals(View.VISIBLE, bar.getVisibility());
                assertFalse(showsUp(activity));
            });
        }
    }

    private static boolean showsUp(MainActivity activity) {
        return (activity.getSupportActionBar().getDisplayOptions() & ActionBar.DISPLAY_HOME_AS_UP) != 0;
    }

    private static void dispatchIme(View root, boolean visible) {
        Insets keyboard = visible ? Insets.of(0, 0, 0, 300) : Insets.NONE;
        WindowInsetsCompat.Builder builder = new WindowInsetsCompat.Builder();
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) {
            // Older platforms deliver a single system window inset including the keyboard.
            builder.setInsets(WindowInsetsCompat.Type.systemBars(), keyboard);
        } else {
            builder.setInsets(WindowInsetsCompat.Type.ime(), keyboard)
                    .setVisible(WindowInsetsCompat.Type.ime(), visible);
        }
        ViewCompat.dispatchApplyWindowInsets(root, builder.build());
    }
}
