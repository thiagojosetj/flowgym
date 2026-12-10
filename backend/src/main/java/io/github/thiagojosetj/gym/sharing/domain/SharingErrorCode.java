package io.github.thiagojosetj.gym.sharing.domain;

public final class SharingErrorCode {

    public static final String SHARE_NOT_FOUND = "SHARE_NOT_FOUND";
    public static final String SHARE_REVOKED = "SHARE_REVOKED";
    public static final String SHARE_EXPIRED = "SHARE_EXPIRED";
    public static final String INVALID_SHARE_PAYLOAD = "INVALID_SHARE_PAYLOAD";
    public static final String INVALID_EXPIRATION = "INVALID_EXPIRATION";
    public static final String SHARE_PAYLOAD_TOO_LARGE = "SHARE_PAYLOAD_TOO_LARGE";
    public static final String ACTIVE_SHARE_LIMIT_REACHED = "ACTIVE_SHARE_LIMIT_REACHED";

    private SharingErrorCode() {
    }
}
