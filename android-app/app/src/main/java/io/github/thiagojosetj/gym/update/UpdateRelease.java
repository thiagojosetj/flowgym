package io.github.thiagojosetj.gym.update;

/** The public GitHub asset metadata. The installer must still check the APK signing identity. */
public record UpdateRelease(String version, int code, long size, String sha256, String url) {}
