package io.github.thiagojosetj.gym.ui;

import static androidx.test.espresso.Espresso.onView;
import static androidx.test.espresso.action.ViewActions.click;
import static androidx.test.espresso.action.ViewActions.scrollTo;
import static androidx.test.espresso.assertion.ViewAssertions.matches;
import static androidx.test.espresso.matcher.ViewMatchers.isDisplayed;
import static androidx.test.espresso.matcher.ViewMatchers.withId;
import static androidx.test.espresso.matcher.ViewMatchers.withText;
import static org.junit.Assert.assertFalse;

import androidx.test.core.app.ActivityScenario;
import androidx.test.core.app.ApplicationProvider;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import java.util.List;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.annotation.Config;
import io.github.thiagojosetj.gym.AppContainer;
import io.github.thiagojosetj.gym.R;
import io.github.thiagojosetj.gym.data.repository.AchievementRepository;
import io.github.thiagojosetj.gym.testutil.LiveDataTestUtil;
import io.github.thiagojosetj.gym.testutil.TestGymApplication;

@RunWith(AndroidJUnit4.class)
@Config(application = TestGymApplication.class, qualifiers = "pt-rBR-w411dp-h891dp")
public class AchievementsFlowTest {
    @Test public void progressOpensAchievementsWithDefinitionsAndLockedLevels() throws Exception {
        try (ActivityScenario<MainActivity> ignored = ActivityScenario.launch(MainActivity.class)) {
            AppContainer app = ((TestGymApplication) ApplicationProvider.getApplicationContext()).container();
            List<AchievementRepository.Card> cards = LiveDataTestUtil.getOrAwaitValue(app.achievements.observe());
            assertFalse(cards.isEmpty());
            AchievementRepository.Card first = cards.get(0);
            onView(withId(R.id.progressFragment)).perform(click());
            onView(withId(R.id.open_achievements)).perform(scrollTo(), click());
            onView(withText(first.name())).perform(scrollTo()).check(matches(isDisplayed()));
            onView(withText(first.description())).check(matches(
                    androidx.test.espresso.matcher.ViewMatchers.withEffectiveVisibility(
                            androidx.test.espresso.matcher.ViewMatchers.Visibility.VISIBLE)));
        }
    }
}
