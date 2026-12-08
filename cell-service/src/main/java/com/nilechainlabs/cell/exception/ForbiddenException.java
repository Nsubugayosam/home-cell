package com.nilechainlabs.cell.exception;

import org.springframework.http.HttpStatus;

/** The caller is authenticated and holds the required permission, but is not authorized against
 *  this specific resource instance — e.g. a {@code CELL_LEADER} acting on a cell they don't lead.
 *  Distinct from Spring Security's permission-level 403 (missing authority entirely), this is the
 *  object-level authorization check Document 4 §33 requires. */
public class ForbiddenException extends BusinessException {
    public ForbiddenException(String message) {
        super(message, HttpStatus.FORBIDDEN, "FORBIDDEN");
    }
}
