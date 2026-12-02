package io.github.thiagojosetj.gym.sharing.web;

import io.github.thiagojosetj.gym.sharing.application.AppLinksProperties;
import io.github.thiagojosetj.gym.sharing.web.WellKnownController.AssetLinkStatement;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class WellKnownControllerTest {

    private static final String FP_1 =
            "aa:bb:cc:dd:ee:ff:00:11:22:33:44:55:66:77:88:99:aa:bb:cc:dd:ee:ff:00:11:22:33:44:55:66:77:88:99";
    private static final String FP_2 =
            "11:22:33:44:55:66:77:88:99:00:aa:bb:cc:dd:ee:ff:11:22:33:44:55:66:77:88:99:00:aa:bb:cc:dd:ee:ff";

    @Test
    void returnsEmptyArrayWhenFingerprintsAreNotConfigured() {
        AppLinksProperties props = new AppLinksProperties("io.github.thiagojosetj.gym", "");
        WellKnownController controller = new WellKnownController(props);

        ResponseEntity<List<AssetLinkStatement>> response = controller.assetLinks();
        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(response.getBody()).isEmpty();
        assertThat(response.getHeaders().getCacheControl()).contains("max-age=3600");
    }

    @Test
    void normalizesMultipleFingerprintsAndBuildsAssetLinksStatement() {
        AppLinksProperties props = new AppLinksProperties(
                " io.github.thiagojosetj.gym ",
                " " + FP_1 + " , " + FP_2 + " , " + FP_1.toUpperCase() + " ");
        WellKnownController controller = new WellKnownController(props);

        ResponseEntity<List<AssetLinkStatement>> response = controller.assetLinks();
        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(response.getBody()).hasSize(1);
        AssetLinkStatement stmt = response.getBody().get(0);
        assertThat(stmt.relation()).containsExactly("delegate_permission/common.handle_all_urls");
        assertThat(stmt.target().namespace()).isEqualTo("android_app");
        assertThat(stmt.target().package_name()).isEqualTo("io.github.thiagojosetj.gym");
        assertThat(stmt.target().sha256_cert_fingerprints())
                .containsExactly(FP_1.toUpperCase(), FP_2.toUpperCase());
    }

    @Test
    void rejectsBlankPackageAndMalformedFingerprint() {
        assertThatThrownBy(() -> new AppLinksProperties("   ", ""))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new AppLinksProperties("io.github.thiagojosetj.gym", "NOT_A_SHA256"))
                .isInstanceOf(IllegalArgumentException.class);
    }
}
