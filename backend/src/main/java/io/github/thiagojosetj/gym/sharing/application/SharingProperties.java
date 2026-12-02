package io.github.thiagojosetj.gym.sharing.application;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "flowgym.sharing")
public record SharingProperties(
        String publicBaseUrl,
        int maxExpirationDays
) {
    public SharingProperties {
        if (publicBaseUrl == null || publicBaseUrl.trim().isEmpty()) {
            throw new IllegalArgumentException("flowgym.sharing.public-base-url must not be blank.");
        }
        String trimmed = publicBaseUrl.trim();
        while (trimmed.endsWith("/")) {
            trimmed = trimmed.substring(0, trimmed.length() - 1);
        }
        publicBaseUrl = trimmed;
        if (maxExpirationDays < 1 || maxExpirationDays > 3650) {
            throw new IllegalArgumentException("flowgym.sharing.max-expiration-days must be between 1 and 3650.");
        }
    }
}
