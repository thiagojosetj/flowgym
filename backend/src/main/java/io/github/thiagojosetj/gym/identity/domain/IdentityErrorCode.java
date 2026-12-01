package io.github.thiagojosetj.gym.identity.domain;

import io.github.thiagojosetj.gym.shared.domain.DomainException;
import org.springframework.http.HttpStatus;

public enum IdentityErrorCode {
    INVALID_EMAIL(HttpStatus.BAD_REQUEST, "Invalid email address."),
    WEAK_PASSWORD(HttpStatus.BAD_REQUEST, "Password must be between 8 characters and 72 UTF-8 bytes."),
    EMAIL_ALREADY_REGISTERED(HttpStatus.CONFLICT, "An account with this email already exists."),
    INVALID_CREDENTIALS(HttpStatus.UNAUTHORIZED, "Invalid email or password."),
    GOOGLE_AUTH_UNAVAILABLE(HttpStatus.SERVICE_UNAVAILABLE, "Google Sign-In is not configured on this server."),
    INVALID_GOOGLE_TOKEN(HttpStatus.UNAUTHORIZED, "Invalid Google ID token."),
    GOOGLE_EMAIL_UNVERIFIED(HttpStatus.UNAUTHORIZED, "Google account email is not verified."),
    REFRESH_TOKEN_INVALID(HttpStatus.UNAUTHORIZED, "Invalid refresh token."),
    REFRESH_TOKEN_EXPIRED(HttpStatus.UNAUTHORIZED, "Refresh token has expired."),
    REFRESH_TOKEN_REUSED(HttpStatus.UNAUTHORIZED, "Refresh token reuse detected; session family revoked."),
    EMAIL_VERIFICATION_TOKEN_INVALID(HttpStatus.BAD_REQUEST, "Invalid email verification token."),
    EMAIL_VERIFICATION_TOKEN_EXPIRED(HttpStatus.BAD_REQUEST, "Email verification token has expired."),
    PASSWORD_RESET_TOKEN_INVALID(HttpStatus.BAD_REQUEST, "Invalid password reset token."),
    PASSWORD_RESET_TOKEN_EXPIRED(HttpStatus.BAD_REQUEST, "Password reset token has expired."),
    ACCOUNT_NOT_FOUND(HttpStatus.NOT_FOUND, "Account not found.");

    private final HttpStatus status;
    private final String defaultMessage;

    IdentityErrorCode(HttpStatus status, String defaultMessage) {
        this.status = status;
        this.defaultMessage = defaultMessage;
    }

    public DomainException exception() {
        return new DomainException(status, name(), defaultMessage);
    }

    public DomainException exception(String message) {
        return new DomainException(status, name(), message);
    }
}
