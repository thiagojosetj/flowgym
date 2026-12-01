package io.github.thiagojosetj.gym.shared.domain;

import org.springframework.http.HttpStatus;

import java.util.Objects;

/**
 * Business or security rule failure mapped to an HTTP status and stable error code.
 */
public class DomainException extends RuntimeException {

    private final HttpStatus status;
    private final String code;

    public DomainException(HttpStatus status, String code, String message) {
        super(Objects.requireNonNull(message, "message"));
        this.status = Objects.requireNonNull(status, "status");
        this.code = Objects.requireNonNull(code, "code");
    }

    public HttpStatus status() {
        return status;
    }

    public String code() {
        return code;
    }
}
