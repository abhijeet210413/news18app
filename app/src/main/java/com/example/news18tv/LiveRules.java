package com.example.news18tv;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

/**
 * The strict "is this video a genuine, currently running live broadcast of the official channel?" test.
 *
 * Input is one item of a YouTube Data API v3 {@code videos.list} response requested with
 * {@code part=snippet,liveStreamingDetails,status,contentDetails}.
 *
 * Every rule must pass. A title that merely says "LIVE" proves nothing and is never looked at.
 */
public final class LiveRules {

    public enum Verdict {
        GENUINE_LIVE,
        /** Malformed item, bad id, or missing sections. Treated as "not live". */
        MALFORMED,
        /** Published by a different channel than the verified official channel. */
        WRONG_CHANNEL,
        /** Has no liveStreamingDetails at all: an ordinary upload or Short. */
        NO_LIVE_DETAILS,
        /** The broadcast has an end time: it is a recording of a past stream. */
        ENDED,
        /** Scheduled but not started yet. */
        UPCOMING,
        /** liveBroadcastContent is not "live" (e.g. "none" = recording), or it never actually started. */
        NOT_LIVE_NOW,
        /** Private / unlisted / otherwise not a public broadcast. */
        NOT_PUBLIC,
        /**
         * Has a fixed, non-zero duration. A stream that is really running has duration P0D;
         * a fixed duration means pre-recorded content (for example a Premiere).
         */
        HAS_FIXED_DURATION
    }

    private LiveRules() {
    }

    public static Verdict evaluate(JsonObject item, String verifiedChannelId, boolean strictDuration) {
        if (item == null || verifiedChannelId == null || verifiedChannelId.isEmpty()) {
            return Verdict.MALFORMED;
        }
        if (!VideoIds.isValid(string(item, "id"))) {
            return Verdict.MALFORMED;
        }
        JsonObject snippet = object(item, "snippet");
        if (snippet == null) {
            return Verdict.MALFORMED;
        }

        // 1. Must belong to the verified official channel.
        if (!verifiedChannelId.equals(string(snippet, "channelId"))) {
            return Verdict.WRONG_CHANNEL;
        }

        // 2. Ordinary uploads / Shorts carry no live streaming details at all.
        JsonObject live = object(item, "liveStreamingDetails");
        if (live == null) {
            return Verdict.NO_LIVE_DETAILS;
        }

        // 3. A broadcast with an end time is a recording, whatever its title or flags say.
        if (!string(live, "actualEndTime").isEmpty()) {
            return Verdict.ENDED;
        }

        // 4. YouTube itself must currently classify it as live.
        String broadcast = string(snippet, "liveBroadcastContent");
        if ("upcoming".equals(broadcast)) {
            return Verdict.UPCOMING;
        }
        if (!"live".equals(broadcast)) {
            return Verdict.NOT_LIVE_NOW;
        }

        // 5. It must really have started.
        if (string(live, "actualStartTime").isEmpty()) {
            return Verdict.NOT_LIVE_NOW;
        }

        // 6. Must be public.
        JsonObject status = object(item, "status");
        if (status == null || !"public".equals(string(status, "privacyStatus"))) {
            return Verdict.NOT_PUBLIC;
        }

        // 7. A running live stream has no fixed length. Pre-recorded Premieres do.
        if (strictDuration) {
            JsonObject content = object(item, "contentDetails");
            String duration = content == null ? "" : string(content, "duration");
            if (!duration.isEmpty() && !"P0D".equals(duration) && !"PT0S".equals(duration)) {
                return Verdict.HAS_FIXED_DURATION;
            }
        }

        return Verdict.GENUINE_LIVE;
    }

    // ---- null-safe JSON helpers (never throw on unexpected shapes) ----

    static String string(JsonObject o, String key) {
        JsonElement e = o == null ? null : o.get(key);
        if (e == null || !e.isJsonPrimitive()) {
            return "";
        }
        return e.getAsString();
    }

    static JsonObject object(JsonObject o, String key) {
        JsonElement e = o == null ? null : o.get(key);
        return (e != null && e.isJsonObject()) ? e.getAsJsonObject() : null;
    }
}
