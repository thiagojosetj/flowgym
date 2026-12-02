package io.github.thiagojosetj.gym.sharing.application;

import org.springframework.boot.context.properties.ConfigurationProperties;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;

/**
 * Configuration properties for Android App Links served at {@code /.well-known/assetlinks.json}.
 */
@ConfigurationProperties(prefix = "flowgym.app-links")
public record AppLinksProperties(
        String androidPackage,
        String androidSha256Fingerprints
) {
    private static final Pattern SHA256_FINGERPRINT_PATTERN =
            Pattern.compile("^([0-9A-F]{2}:){31}[0-9A-F]{2}$");

    public AppLinksProperties {
        if (androidPackage == null || androidPackage.trim().isEmpty()) {
            throw new IllegalArgumentException("flowgym.app-links.android-package must not be blank.");
        }
        androidPackage = androidPackage.trim();
        parseFingerprints(androidSha256Fingerprints);
    }

    public List<String> parsedFingerprints() {
        return parseFingerprints(androidSha256Fingerprints);
    }

    private static List<String> parseFingerprints(String raw) {
        if (raw == null || raw.trim().isEmpty()) {
            return List.of();
        }
        String[] parts = raw.split(",");
        List<String> result = new ArrayList<>();
        for (String part : parts) {
            String normalized = part.trim().toUpperCase(Locale.ROOT);
            if (normalized.isEmpty()) {
                continue;
            }
            if (!SHA256_FINGERPRINT_PATTERN.matcher(normalized).matches()) {
                throw new IllegalArgumentException(
                        "Invalid SHA-256 certificate fingerprint in flowgym.app-links.android-sha256-fingerprints.");
            }
            if (!result.contains(normalized)) {
                result.add(normalized);
            }
        }
        return Collections.unmodifiableList(result);
    }
}
