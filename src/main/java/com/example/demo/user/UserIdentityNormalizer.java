package com.example.demo.user;

import java.util.Locale;
import java.util.regex.Pattern;

public final class UserIdentityNormalizer {

    public static final int MIN_USERNAME_LENGTH = 3;
    public static final int MAX_USERNAME_LENGTH = 33;
    public static final String USERNAME_WRITE_PATTERN = "^[A-Za-z0-9_-]{3,33}$";
    public static final String USERNAME_WRITE_MESSAGE =
            "Username may only contain ASCII letters, digits, underscores, and hyphens";

    private static final Pattern VALID_WRITE_USERNAME = Pattern.compile(USERNAME_WRITE_PATTERN);

    private UserIdentityNormalizer() {
    }

    public static String canonicalUsername(String username) {
        return username == null ? null : username.strip();
    }

    public static String canonicalEmail(String email) {
        return email == null ? null : email.strip().toLowerCase(Locale.ROOT);
    }

    public static boolean hasValidUsernameLength(String username) {
        String canonical = canonicalUsername(username);
        return canonical != null
                && canonical.length() >= MIN_USERNAME_LENGTH
                && canonical.length() <= MAX_USERNAME_LENGTH;
    }

    public static boolean isValidUsernameForWrite(String username) {
        String canonical = canonicalUsername(username);
        return canonical != null && VALID_WRITE_USERNAME.matcher(canonical).matches();
    }
}
