package com.shiv.chat_bakend.security;

import java.util.regex.Pattern;

/**
 * Shared password policy enforced across registration, password change, and password reset.
 */
public final class PasswordPolicyValidator {

    public static final int MIN_LENGTH = 4;
    public static final int MAX_LENGTH = 72; // BCrypt max input bytes

    private static final Pattern UPPERCASE = Pattern.compile("[A-Z]");
    private static final Pattern LOWERCASE = Pattern.compile("[a-z]");
    private static final Pattern DIGIT = Pattern.compile("\\d");
    private static final Pattern SPECIAL = Pattern.compile("[^A-Za-z0-9\\s]");

    private PasswordPolicyValidator() {}

    public static void validate(String password, String confirmPassword) {
        if (password == null || password.isEmpty()) {
            throw new IllegalArgumentException("Password is required.");
        }
        if (!password.equals(password.trim())) {
            throw new IllegalArgumentException("Password must not start or end with spaces.");
        }
        if (password.length() < MIN_LENGTH || password.length() > MAX_LENGTH) {
            throw new IllegalArgumentException("Password must be between 4 and 72 characters.");
        }
        if (!UPPERCASE.matcher(password).find()
                || !LOWERCASE.matcher(password).find()
                || !DIGIT.matcher(password).find()
                || !SPECIAL.matcher(password).find()) {
            throw new IllegalArgumentException(
                    "Password must include at least one uppercase letter, one lowercase letter, one digit, and one special character."
            );
        }
        if (confirmPassword == null || !password.equals(confirmPassword)) {
            throw new IllegalArgumentException("Password confirmation does not match.");
        }
    }
}
