package com.example.news18tv;

import java.util.regex.Pattern;

/** YouTube video ids are exactly 11 characters of [A-Za-z0-9_-]. Anything else is never launched. */
public final class VideoIds {

    private static final Pattern VIDEO_ID = Pattern.compile("^[A-Za-z0-9_-]{11}$");

    private VideoIds() {
    }

    public static boolean isValid(String id) {
        return id != null && VIDEO_ID.matcher(id).matches();
    }
}
