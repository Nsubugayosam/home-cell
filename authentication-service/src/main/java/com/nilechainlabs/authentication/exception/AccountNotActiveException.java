package com.nilechainlabs.authentication.exception;

import org.springframework.http.HttpStatus;

/**
 * Thrown by {@code AuthService#validateJwtToken} when a cryptographically-valid access token
 * belongs to a user whose account is no longer {@code ACTIVE} (or no longer exists). Surfaced by
 * {@code AuthController#validateToken} as a structured 403 (see its {@code ErrorResponse} body)
 * rather than the generic 401 used for a malformed/expired token — the gateway forwards this body
 * verbatim so the SPA can raise a blocking "account suspended/deactivated" dialog instead of
 * running the generic session-expired flow.
 */
public class AccountNotActiveException extends RuntimeException {

    public static final String ERROR_SUSPENDED = "ACCOUNT_SUSPENDED";
    public static final String ERROR_DEACTIVATED = "ACCOUNT_DEACTIVATED";
    public static final String ERROR_NOT_ACTIVE = "ACCOUNT_NOT_ACTIVE";

    private final String accountStatus;

    public AccountNotActiveException(String accountStatus) {
        super(buildMessage(accountStatus));
        this.accountStatus = accountStatus;
    }

    private static String buildMessage(String accountStatus) {
        if ("SUSPENDED".equals(accountStatus)) {
            return "Account is suspended.";
        }
        if ("INACTIVE".equals(accountStatus)) {
            return "Account is deactivated.";
        }
        return "Account is not active. Status: " + accountStatus;
    }

    public HttpStatus getHttpStatus() {
        return HttpStatus.FORBIDDEN;
    }

    public String getErrorCode() {
        if ("SUSPENDED".equals(accountStatus)) {
            return ERROR_SUSPENDED;
        }
        if ("INACTIVE".equals(accountStatus)) {
            return ERROR_DEACTIVATED;
        }
        return ERROR_NOT_ACTIVE;
    }

    public String getAccountStatus() {
        return accountStatus;
    }
}
