package io.github.thiagojosetj.gym.ui.sharing;

import android.content.Context;
import android.content.res.Resources;

import androidx.test.core.app.ApplicationProvider;
import androidx.test.ext.junit.runners.AndroidJUnit4;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.annotation.Config;

import io.github.thiagojosetj.gym.data.repository.ShareRepository.ShareException;
import io.github.thiagojosetj.gym.data.repository.ShareRepository.ShareFailure;
import io.github.thiagojosetj.gym.testutil.TestGymApplication;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

@RunWith(AndroidJUnit4.class)
@Config(application = TestGymApplication.class, qualifiers = "pt-rBR-w411dp-h891dp")
public class ShareErrorMappingTest {

    @Test
    public void mapsPublishSheetErrorsExplicitly() {
        Context context = ApplicationProvider.getApplicationContext();
        Resources res = context.getResources();

        assertTrue(SharePublishSheet.mapErrorMessage(
                res, new ShareException(ShareFailure.PAYLOAD_TOO_LARGE, "413"))
                .contains("limite de tamanho"));
        assertTrue(SharePublishSheet.mapErrorMessage(
                res, new ShareException(ShareFailure.ACTIVE_LIMIT_REACHED, "429 quota"))
                .contains("Limite de links ativos atingido"));
        assertTrue(SharePublishSheet.mapErrorMessage(
                res, new ShareException(ShareFailure.RATE_LIMITED, "429 rate"))
                .contains("Muitas requisições em sequência"));
        assertTrue(SharePublishSheet.mapErrorMessage(
                res, new ShareException(ShareFailure.AUTH_REQUIRED, "401"))
                .contains("Entre em uma conta"));
        assertTrue(SharePublishSheet.mapErrorMessage(
                res, new ShareException(ShareFailure.OFFLINE, "offline"))
                .contains("Sem conexão"));
        assertTrue(SharePublishSheet.mapErrorMessage(
                res, new ShareException(ShareFailure.SERVER_ERROR, "500"))
                .contains("Não foi possível concluir"));
    }

    @Test
    public void mapsImportFragmentErrorsExplicitlyIncludingRateLimit() {
        Context context = ApplicationProvider.getApplicationContext();
        Resources res = context.getResources();

        assertTrue(ShareImportFragment.mapError(res, ShareFailure.RATE_LIMITED)
                .contains("Muitas requisições em sequência"));
        assertTrue(ShareImportFragment.mapError(res, ShareFailure.REVOKED)
                .contains("revogado"));
        assertTrue(ShareImportFragment.mapError(res, ShareFailure.EXPIRED)
                .contains("expirou"));
    }

    @Test
    public void mapsMySharesErrorsExplicitlyIncludingRateLimit() {
        Context context = ApplicationProvider.getApplicationContext();
        Resources res = context.getResources();

        assertTrue(MySharesFragment.mapError(res, ShareFailure.RATE_LIMITED)
                .contains("Muitas requisições em sequência"));
        assertTrue(MySharesFragment.mapError(res, ShareFailure.AUTH_REQUIRED)
                .contains("Entre em uma conta"));
        assertTrue(MySharesFragment.mapError(res, ShareFailure.OFFLINE)
                .contains("Sem conexão"));
        assertEquals(res.getString(io.github.thiagojosetj.gym.R.string.share_error_server),
                MySharesFragment.mapError(res, ShareFailure.SERVER_ERROR));
    }
}
