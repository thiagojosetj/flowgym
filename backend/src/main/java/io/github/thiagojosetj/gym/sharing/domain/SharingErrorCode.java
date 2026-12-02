package io.github.thiagojosetj.gym.sharing.domain;

public final class SharingErrorCode {

    public static final String SHARE_NOT_FOUND = "SHARE_NOT_FOUND";
    public static final String SHARE_REVOKED = "SHARE_REVOKED";
    public static final String SHARE_EXPIRED = "SHARE_EXPIRED";
    public static final String INVALID_SHARE_PAYLOAD = "INVALID_SHARE_PAYLOAD";
    public static final String INVALID_EXPIRATION = "INVALID_EXPIRATION";

    private SharingErrorCode() {
    }
}
