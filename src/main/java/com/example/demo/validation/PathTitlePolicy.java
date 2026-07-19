package com.example.demo.validation;

public final class PathTitlePolicy {

    public static final String SAFE_TITLE_PATTERN = "^[^/\\\\?#\\p{Cntrl}]+$";
    public static final String SAFE_TITLE_MESSAGE =
            "Title cannot contain /, \\, ?, #, or control characters";

    private PathTitlePolicy() {
    }

    public static String normalize(String value) {
        return value == null ? null : value.strip();
    }
}
