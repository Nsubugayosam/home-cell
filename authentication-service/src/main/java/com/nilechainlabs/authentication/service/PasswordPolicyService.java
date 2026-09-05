package com.nilechainlabs.authentication.service;

import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.security.SecureRandom;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.function.IntPredicate;

/**
 * Single source of truth for the platform's password policy. Configured locally via
 * {@code app.password-policy.*} properties (defaults match Document 8) — there is no
 * configuration-service in Home Cell's architecture to query these from remotely.
 * {@link UserService}'s temporary-password generator and every user-chosen-password path
 * (register/change-password/reset-password/admin-set-password) both route through here so the
 * same rules apply everywhere.
 */
@Service
@RequiredArgsConstructor
public class PasswordPolicyService {

    private static final String PWD_UPPER = "ABCDEFGHJKLMNPQRSTUVWXYZ";
    private static final String PWD_LOWER = "abcdefghijkmnopqrstuvwxyz";
    private static final String PWD_DIGITS = "23456789";
    private static final String PWD_SYMBOLS = "!@#$%^&*";
    private static final SecureRandom PWD_RANDOM = new SecureRandom();

    @Value("${app.password-policy.min-length:8}")
    private int minLength;

    @Value("${app.password-policy.min-uppercase:1}")
    private int minUpper;

    @Value("${app.password-policy.min-lowercase:1}")
    private int minLower;

    @Value("${app.password-policy.min-digits:1}")
    private int minDigits;

    @Value("${app.password-policy.min-special-chars:1}")
    private int minSymbols;

    /** Generates a random temporary password that satisfies the platform's configured password policy. */
    public String generateTemporaryPassword() {
        int minLength = Math.max(this.minLength, 8);
        int minUpper = this.minUpper;
        int minLower = this.minLower;
        int minDigits = this.minDigits;
        int minSymbols = this.minSymbols;

        List<Character> chars = new ArrayList<>();
        appendRandom(chars, PWD_UPPER, minUpper);
        appendRandom(chars, PWD_LOWER, minLower);
        appendRandom(chars, PWD_DIGITS, minDigits);
        appendRandom(chars, PWD_SYMBOLS, minSymbols);

        String all = PWD_UPPER + PWD_LOWER + PWD_DIGITS + PWD_SYMBOLS;
        while (chars.size() < minLength) {
            chars.add(all.charAt(PWD_RANDOM.nextInt(all.length())));
        }

        Collections.shuffle(chars, PWD_RANDOM);
        StringBuilder sb = new StringBuilder(chars.size());
        chars.forEach(sb::append);
        return sb.toString();
    }

    private void appendRandom(List<Character> chars, String pool, int count) {
        for (int i = 0; i < count; i++) {
            chars.add(pool.charAt(PWD_RANDOM.nextInt(pool.length())));
        }
    }

    /**
     * Enforces the configured policy (min length / uppercase / lowercase / digits / special chars)
     * against a user-chosen password. Throws {@link IllegalArgumentException} — already mapped to
     * a 400 response by every controller method that creates/updates a user — describing every
     * rule the password fails, so the caller can render field-level feedback instead of a generic
     * rejection.
     */
    public void validate(String rawPassword) {
        if (rawPassword == null || rawPassword.isBlank()) {
            throw new IllegalArgumentException("Password is required");
        }

        int minLength = Math.max(this.minLength, 1);
        int minUpper = this.minUpper;
        int minLower = this.minLower;
        int minDigits = this.minDigits;
        int minSymbols = this.minSymbols;

        List<String> violations = new ArrayList<>();
        if (rawPassword.length() < minLength) {
            violations.add(minLength + "+ characters");
        }
        if (countMatching(rawPassword, Character::isUpperCase) < minUpper) {
            violations.add(minUpper + "+ uppercase letter(s)");
        }
        if (countMatching(rawPassword, Character::isLowerCase) < minLower) {
            violations.add(minLower + "+ lowercase letter(s)");
        }
        if (countMatching(rawPassword, Character::isDigit) < minDigits) {
            violations.add(minDigits + "+ digit(s)");
        }
        if (countMatching(rawPassword, ch -> !Character.isLetterOrDigit(ch)) < minSymbols) {
            violations.add(minSymbols + "+ special character(s)");
        }

        if (!violations.isEmpty()) {
            throw new IllegalArgumentException(
                    "Password does not meet policy: requires " + String.join(", ", violations));
        }
    }

    private int countMatching(String s, IntPredicate predicate) {
        int count = 0;
        for (int i = 0; i < s.length(); i++) {
            if (predicate.test(s.charAt(i))) count++;
        }
        return count;
    }
}
