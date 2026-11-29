/*
 * Copyright (c) 2026 IANEL Technologies. All rights reserved.
 * Designed and developed by IANEL Technologies.
 */
package com.moviq.backend.validation;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.RepeatedTest;
import org.junit.jupiter.api.Test;

/** The Company Portal rule: 2 letters, 1 special character, 3 numbers, no spaces, 6-64 characters. */
class PasswordPolicyTest {

    @Test
    void acceptsPasswordsThatKeepTheRule() {
        assertThat(PasswordPolicy.isValid("Amsidel@2026")).isTrue();
        assertThat(PasswordPolicy.isValid("ab#123")).isTrue();
    }

    @Test
    void refusesPasswordsThatMissAPart() {
        assertThat(PasswordPolicy.isValid("a#1234")).as("one letter").isFalse();
        assertThat(PasswordPolicy.isValid("abc1234")).as("no special character").isFalse();
        assertThat(PasswordPolicy.isValid("abcd#12")).as("two numbers").isFalse();
        assertThat(PasswordPolicy.isValid("ab# 123")).as("a space").isFalse();
        assertThat(PasswordPolicy.isValid("a#12")).as("too short").isFalse();
        assertThat(PasswordPolicy.isValid("ab#123" + "x".repeat(60))).as("too long").isFalse();
        assertThat(PasswordPolicy.isValid(null)).isFalse();
    }

    @RepeatedTest(20)
    void generatedPasswordsKeepTheRule() {
        assertThat(PasswordPolicy.isValid(PasswordPolicy.generate())).isTrue();
    }
}
