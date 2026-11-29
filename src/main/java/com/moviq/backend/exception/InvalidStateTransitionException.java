/*
 * Copyright (c) 2026 IANEL Technologies. All rights reserved.
 * Designed and developed by IANEL Technologies.
 */
package com.moviq.backend.exception;

import org.springframework.http.HttpStatus;

/** A status change the workflow does not allow (HTTP 409). */
public class InvalidStateTransitionException extends ApiException {

    public InvalidStateTransitionException(String entity, Object from, Object to) {
        super(HttpStatus.CONFLICT, entity + " cannot move from " + from + " to " + to);
    }
}
