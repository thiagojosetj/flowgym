package io.github.thiagojosetj.gym.ui.sharing;

import android.content.ClipboardManager;
import android.content.Context;
import android.view.View;

import androidx.recyclerview.widget.RecyclerView;
import androidx.test.core.app.ActivityScenario;
import androidx.test.core.app.ApplicationProvider;
import androidx.test.ext.junit.runners.AndroidJUnit4;

import org.json.JSONArray;
import org.json.JSONObject;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.annotation.Config;

import java.io.IOException;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;

import io.github.thiagojosetj.gym.AppContainer;
import io.github.thiagojosetj.gym.R;
import io.github.thiagojosetj.gym.data.local.entity.AppMetadataEntity;
import io.github.thiagojosetj.gym.data.prefs.SecureTokenStore.AuthSession;
import io.github.thiagojosetj.gym.data.remote.HttpTransport.HttpResponse;
import io.github.thiagojosetj.gym.domain.sharing.ShareKind;
import io.github.thiagojosetj.gym.testutil.TestGymApplication;
import io.github.thiagojosetj.gym.ui.MainActivity;

import static androidx.test.espresso.Espresso.onView;
import static androidx.test.espresso.Espresso.openActionBarOverflowOrOptionsMenu;
import static androidx.test.espresso.action.ViewActions.click;
import static androidx.test.espresso.action.ViewActions.scrollTo;
import static androidx.test.espresso.assertion.ViewAssertions.matches;
import static androidx.test.espresso.matcher.RootMatchers.isDialog;
import static androidx.test.espresso.matcher.ViewMatchers.Visibility;
import static androidx.test.espresso.matcher.ViewMatchers.isDisplayed;
import static androidx.test.espresso.matcher.ViewMatchers.withEffectiveVisibility;
import static androidx.test.espresso.matcher.ViewMatchers.withId;
import static androidx.test.espresso.matcher.ViewMatchers.withText;
import static org.hamcrest.Matchers.allOf;
import static org.hamcrest.Matchers.containsString;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

@RunWith(AndroidJUnit4.class)
@Config(application = TestGymApplication.class, qualifiers = "pt-rBR-w411dp-h891dp")
public class MySharesFlowTest {

    @Test
    public void settingsHidesMySharesWhenSignedOutAndOpensListWhenSignedIn() {
        TestGymApplication app = ApplicationProvider.getApplicationContext();
        AppContainer container = app.container();

        try (ActivityScenario<MainActivity> ignored = ActivityScenario.launch(MainActivity.class)) {
            onView(withId(R.id.action_settings)).perform(click());
            onView(withId(R.id.btn_account_shared_links))
                    .check(matches(withEffectiveVisibility(Visibility.GONE)));
        }

        String userId = container.database.metadataDao().get(AppMetadataEntity.KEY_CURRENT_USER_ID);
        signIn(container, userId);
        app.setHttpTransport(req -> {
            if ("GET".equals(req.method) && req.url.endsWith("/api/v1/shares")) {
                return new HttpResponse(200, "[]");
            }
            throw new IOException("Unexpected: " + req.method + " " + req.url);
        });

        try (ActivityScenario<MainActivity> ignored = ActivityScenario.launch(MainActivity.class)) {
            onView(withId(R.id.action_settings)).perform(click());
            onView(withId(R.id.btn_account_shared_links))
                    .perform(scrollTo())
                    .check(matches(withEffectiveVisibility(Visibility.VISIBLE)))
                    .perform(click());
            onView(withId(R.id.my_shares_empty_container)).check(matches(isDisplayed()));
        }
    }

    @Test
    public void displaysActiveExpiredAndRevokedSharesHonestlyHidingActionsOnInactiveAndRevokesWithConfirmation()
            throws Exception {
        TestGymApplication app = ApplicationProvider.getApplicationContext();
        AppContainer container = app.container();
        String userId = container.database.metadataDao().get(AppMetadataEntity.KEY_CURRENT_USER_ID);
        signIn(container, userId);

        String nowMinus1h = container.clock.instant().minusSeconds(3600).toString();
        String nowPlus24h = container.clock.instant().plusSeconds(86_400).toString();
        AtomicBoolean revoked = new AtomicBoolean(false);

        app.setHttpTransport(req -> {
            try {
                if ("GET".equals(req.method) && req.url.endsWith("/api/v1/shares")) {
                    JSONArray arr = new JSONArray();
                    arr.put(shareJson("sh-active", ShareKind.WORKOUT_TEMPLATE, "Push Ativo",
                            "ABCD2345", false, false, nowPlus24h,
                            revoked.get() ? container.clock.instant().toString() : null));
                    arr.put(shareJson("sh-expired", ShareKind.ROUTINE, "Rotina Expirada",
                            "EFGH2345", true, false, nowMinus1h, null));
                    arr.put(shareJson("sh-revoked", ShareKind.WORKOUT_TEMPLATE, "Pull Revogado",
                            "JKLM2345", false, true, null, nowMinus1h));
                    return new HttpResponse(200, arr.toString());
                }
                if ("DELETE".equals(req.method) && req.url.endsWith("/api/v1/shares/sh-active")) {
                    revoked.set(true);
                    return new HttpResponse(204, "");
                }
                throw new AssertionError("Unexpected request: " + req.method + " " + req.url);
            } catch (Exception e) {
                throw new IOException(e);
            }
        });

        try (ActivityScenario<MainActivity> scenario = ActivityScenario.launch(MainActivity.class)) {
            onView(withId(R.id.action_settings)).perform(click());
            onView(withId(R.id.btn_account_shared_links)).perform(scrollTo(), click());

            onView(withId(R.id.my_shares_summary)).check(matches(withText(
                    "3 links publicados (1 ativo · 2 expirados ou revogados)")));

            scenario.onActivity(activity -> {
                RecyclerView list = activity.findViewById(R.id.my_shares_list);
                assertEquals(3, list.getAdapter().getItemCount());

                View activeCard = holderViewAt(list, 0);
                assertText(activeCard, R.id.share_item_title, "Push Ativo");
                assertText(activeCard, R.id.share_item_status, "Ativo");
                assertText(activeCard, R.id.share_item_meta, "Treino · ABCD-2345");
                assertText(activeCard, R.id.share_item_privacy,
                        "Cargas planejadas: não incluídas · Observações: não incluídas");
                assertEquals(View.VISIBLE, activeCard.findViewById(R.id.share_item_actions).getVisibility());

                View expiredCard = holderViewAt(list, 1);
                assertText(expiredCard, R.id.share_item_title, "Rotina Expirada");
                assertText(expiredCard, R.id.share_item_status, "Expirado");
                assertText(expiredCard, R.id.share_item_meta, "Rotina · EFGH-2345");
                assertText(expiredCard, R.id.share_item_privacy,
                        "Cargas planejadas: incluídas · Observações: não incluídas");
                assertEquals(View.GONE, expiredCard.findViewById(R.id.share_item_actions).getVisibility());

                View revokedCard = holderViewAt(list, 2);
                assertText(revokedCard, R.id.share_item_title, "Pull Revogado");
                assertText(revokedCard, R.id.share_item_status, "Revogado");
                assertEquals(View.GONE, revokedCard.findViewById(R.id.share_item_actions).getVisibility());
            });

            // Copy code and link from the single active item
            onView(allOf(withId(R.id.button_copy_code), isDisplayed())).perform(click());
            ClipboardManager cm = (ClipboardManager) app.getSystemService(Context.CLIPBOARD_SERVICE);
            assertEquals("ABCD-2345", cm.getPrimaryClip().getItemAt(0).getText().toString());

            onView(allOf(withId(R.id.button_copy_link), isDisplayed())).perform(click());
            assertEquals("https://flowgym.app/s/ABCD2345",
                    cm.getPrimaryClip().getItemAt(0).getText().toString());

            // Revoke must ask for explicit confirmation naming the code before calling DELETE
            onView(allOf(withId(R.id.button_revoke_share), isDisplayed())).perform(click());
            assertFalse(revoked.get());
            onView(withText(R.string.share_revoke_confirm_title)).inRoot(isDialog()).check(matches(isDisplayed()));
            onView(withText(containsString("ABCD-2345"))).inRoot(isDialog()).check(matches(isDisplayed()));
            onView(withText(R.string.share_revoke_button)).inRoot(isDialog()).perform(click());

            assertTrue(revoked.get());
            onView(withId(R.id.my_shares_summary)).check(matches(withText(
                    "3 links publicados (0 ativo · 3 expirados ou revogados)")));

            scenario.onActivity(activity -> {
                RecyclerView list = activity.findViewById(R.id.my_shares_list);
                View nowRevokedCard = holderViewAt(list, 0);
                assertText(nowRevokedCard, R.id.share_item_status, "Revogado");
                assertEquals(View.GONE, nowRevokedCard.findViewById(R.id.share_item_actions).getVisibility());
            });
        }
    }

    @Test
    public void handlesUnauthenticatedOfflineAndEmptyStatesWithRetry() {
        TestGymApplication app = ApplicationProvider.getApplicationContext();
        AppContainer container = app.container();

        // Signed out user enters via Templates overflow menu -> explicit AUTH_REQUIRED message
        try (ActivityScenario<MainActivity> ignored = ActivityScenario.launch(MainActivity.class)) {
            onView(withId(R.id.templateListFragment)).perform(click());
            openActionBarOverflowOrOptionsMenu(app);
            onView(withText(R.string.my_shares_menu)).perform(click());

            onView(withId(R.id.my_shares_error_container)).check(matches(isDisplayed()));
            onView(withId(R.id.my_shares_error_text)).check(matches(withText(R.string.my_shares_error_auth)));
        }

        // Signed in but offline -> OFFLINE error, then retry succeeds with empty state
        String userId = container.database.metadataDao().get(AppMetadataEntity.KEY_CURRENT_USER_ID);
        signIn(container, userId);
        AtomicInteger calls = new AtomicInteger(0);
        app.setHttpTransport(req -> {
            if (calls.getAndIncrement() == 0) {
                throw new IOException("No network");
            }
            return new HttpResponse(200, "[]");
        });

        try (ActivityScenario<MainActivity> ignored = ActivityScenario.launch(MainActivity.class)) {
            onView(withId(R.id.templateListFragment)).perform(click());
            openActionBarOverflowOrOptionsMenu(app);
            onView(withText(R.string.my_shares_menu)).perform(click());

            onView(withId(R.id.my_shares_error_container)).check(matches(isDisplayed()));
            onView(withId(R.id.my_shares_error_text)).check(matches(withText(R.string.share_error_offline)));

            onView(withId(R.id.button_my_shares_retry)).perform(click());
            onView(withId(R.id.my_shares_empty_container)).check(matches(isDisplayed()));
            onView(withText(R.string.my_shares_empty_title)).check(matches(isDisplayed()));
        }
    }

    private static View holderViewAt(RecyclerView list, int position) {
        RecyclerView.ViewHolder vh = list.findViewHolderForAdapterPosition(position);
        if (vh == null) {
            list.scrollToPosition(position);
            list.measure(
                    View.MeasureSpec.makeMeasureSpec(list.getWidth(), View.MeasureSpec.EXACTLY),
                    View.MeasureSpec.makeMeasureSpec(2000, View.MeasureSpec.AT_MOST));
            list.layout(0, 0, list.getWidth(), 2000);
            vh = list.findViewHolderForAdapterPosition(position);
        }
        if (vh == null) {
            throw new AssertionError("Missing ViewHolder at position " + position);
        }
        return vh.itemView;
    }

    private static void assertText(View root, int viewId, String expected) {
        android.widget.TextView tv = root.findViewById(viewId);
        assertEquals(expected, tv.getText().toString());
    }

    private static void signIn(AppContainer container, String userId) {
        container.tokenStore.save(new AuthSession(
                userId,
                "athlete@flowgym.app",
                "Thiago",
                "acc-1",
                "ref-1",
                container.clock.millis() + 120_000L,
                "Pixel",
                "https://api.flowgym.app"));
    }

    private static JSONObject shareJson(
            String id, ShareKind kind, String title, String code,
            boolean weights, boolean notes, String expiresAt, String revokedAt) throws Exception {
        JSONObject obj = new JSONObject();
        obj.put("id", id);
        obj.put("kind", kind.name());
        obj.put("sourceId", "src-" + id);
        obj.put("title", title);
        obj.put("code", code);
        obj.put("token", "tok-" + code);
        obj.put("shareUrl", "https://flowgym.app/s/" + code);
        obj.put("deepLinkUrl", "flowgym://share/" + code);
        obj.put("includePlannedWeights", weights);
        obj.put("includeNotes", notes);
        obj.put("createdAt", "2026-09-21T12:00:00Z");
        obj.put("expiresAt", expiresAt == null ? JSONObject.NULL : expiresAt);
        obj.put("revokedAt", revokedAt == null ? JSONObject.NULL : revokedAt);
        return obj;
    }
}
