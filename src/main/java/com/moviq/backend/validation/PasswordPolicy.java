/*
 * Copyright (c) 2026 IANEL Technologies. All rights reserved.
 * Designed and developed by IANEL Technologies.
 */
package com.moviq.backend.validation;

import java.security.SecureRandom;

/**
 * Sign-in password rule, the same as Company Portal's PIN rule: at least 2 letters, 1 special character and 3 numbers
 * (6 characters minimum), no spaces. The web app checks the same rule while the user types
 * (moviq-web portal/core/password-policy.ts).
 */
public final class PasswordPolicy {

    public static final String RULE =
            "Password must have at least 2 letters, 1 special character and 3 numbers (no spaces)";

    public static final int MIN_LENGTH = 6;
    public static final int MAX_LENGTH = 64;

    private static final SecureRandom RANDOM = new SecureRandom();
    private static final String LETTERS = "ABCDEFGHJKLMNPQRSTUVWXYZabcdefghijkmnpqrstuvwxyz";
    private static final String SPECIALS = "@#$!%*?";

    private PasswordPolicy() {
    }

    public static boolean isValid(String password) {
        if (password == null || password.length() < MIN_LENGTH || password.length() > MAX_LENGTH) {
            return false;
        }
        int letters = 0;
        int digits = 0;
        int specials = 0;
        for (char c : password.toCharArray()) {
            if (Character.isWhitespace(c)) {
                return false;
            } else if ((c >= 'a' && c <= 'z') || (c >= 'A' && c <= 'Z')) {
                letters++;
            } else if (c >= '0' && c <= '9') {
                digits++;
            } else {
                specials++;
            }
        }
        return letters >= 2 && digits >= 3 && specials >= 1;
    }

    /** A random temporary password that keeps the rule, e.g. "Kmtrwq@4821" (first start without a configured one). */
    public static String generate() {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < 6; i++) {
            sb.append(LETTERS.charAt(RANDOM.nextInt(LETTERS.length())));
        }
        sb.append(SPECIALS.charAt(RANDOM.nextInt(SPECIALS.length())));
        for (int i = 0; i < 4; i++) {
            sb.append(RANDOM.nextInt(10));
        }
        return sb.toString();
    }
}
