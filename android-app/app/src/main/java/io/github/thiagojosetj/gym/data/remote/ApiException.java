package io.github.thiagojosetj.gym.data.remote;

import androidx.annotation.Nullable;

/**
 * HTTP/ProblemDetail error returned by the FlowGym backend.
 */
public final class ApiException extends Exception {

    public static final String CODE_INVALID_SERVER_RESPONSE = "INVALID_SERVER_RESPONSE";

    public final int statusCode;
    @Nullable
    public final String errorCode;

    public ApiException(int statusCode, @Nullable String errorCode, String message) {
        super(message);
        this.statusCode = statusCode;
        this.errorCode = errorCode;
    }

    public ApiException(int statusCode, @Nullable String errorCode, String message, @Nullable Throwable cause) {
        super(message, cause);
        this.statusCode = statusCode;
        this.errorCode = errorCode;
    }

    public boolean isUnauthorized() {
        return statusCode == 401;
    }

    public boolean isTransient() {
        return statusCode == 408 || statusCode == 429 || statusCode >= 500;
    }
}
