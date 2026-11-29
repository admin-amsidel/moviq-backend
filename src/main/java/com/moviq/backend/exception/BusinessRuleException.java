/*
 * Copyright (c) 2026 IANEL Technologies. All rights reserved.
 * Designed and developed by IANEL Technologies.
 */
package com.moviq.backend.exception;

import org.springframework.http.HttpStatus;

/** A request that is well-formed but breaks a business rule (HTTP 422). The code names the rule, for logs and tests. */
public class BusinessRuleException extends ApiException {

    private final String code;

    public BusinessRuleException(String code, String message) {
        super(HttpStatus.UNPROCESSABLE_CONTENT, message);
        this.code = code;
    }

    public String getCode() {
        return code;
    }
}
