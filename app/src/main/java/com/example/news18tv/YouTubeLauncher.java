package com.example.news18tv;

import android.content.ActivityNotFoundException;
import android.content.Context;
import android.content.Intent;
import android.net.Uri;

/** Opens one already-verified live video id in the YouTube app. */
final class YouTubeLauncher {

    /** YouTube on Android TV and Google TV (including Sony Bravia). */
    static final String YOUTUBE_TV_PACKAGE = "com.google.android.youtube.tv";

    enum Outcome { LAUNCHED, YOUTUBE_MISSING, INVALID_ID }

    private YouTubeLauncher() {
    }

    static Outcome open(Context context, String verifiedLiveVideoId) {
        if (!VideoIds.isValid(verifiedLiveVideoId)) {
            return Outcome.INVALID_ID; // nothing unverified or malformed is ever launched
        }
        Uri uri = Uri.parse("https://www.youtube.com/watch?v=" + verifiedLiveVideoId);

        // 1. The YouTube TV app, explicitly.
        try {
            context.startActivity(new Intent(Intent.ACTION_VIEW, uri).setPackage(YOUTUBE_TV_PACKAGE));
            return Outcome.LAUNCHED;
        } catch (ActivityNotFoundException | SecurityException ignored) {
            // not installed / not allowed: fall through
        }
        // 2. Whatever app on this TV handles YouTube links (still the same verified video id).
        try {
            context.startActivity(new Intent(Intent.ACTION_VIEW, uri));
            return Outcome.LAUNCHED;
        } catch (ActivityNotFoundException | SecurityException ignored) {
            return Outcome.YOUTUBE_MISSING;
        }
    }
}
