package com.nilechainlabs.authentication.exception;

import org.springframework.http.HttpStatus;

/**
 * A refresh token already revoked by rotation was presented again — the canonical signature of a
 * stolen refresh token. Every active session for the token's owner has already been revoked by
 * the time this is thrown (see {@code SessionService#rotate}); the caller cannot recover the
 * session, only report the failure and require a fresh login.
 */
public class RefreshTokenReuseDetectedException extends BusinessException {
    public RefreshTokenReuseDetectedException(String message) {
        super(message, HttpStatus.UNAUTHORIZED, "REFRESH_TOKEN_REUSE_DETECTED");
    }
}
