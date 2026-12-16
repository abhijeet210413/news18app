package com.example.news18tv;

/**
 * Outcome of one live verification.
 *
 * Invariant: {@link #videoId} is non-null if and only if {@link #status} is {@link Status#LIVE}.
 * There is deliberately no "best effort" or "last known" video in any other state.
 */
public final class LiveCheckResult {

    public enum Status {
        /** A broadcast that passed every live-only rule right now. */
        LIVE,
        /** The official channel was reached and has no verified live broadcast. */
        NOT_LIVE,
        /** YouTube could not be reached (no internet, DNS, timeout). */
        OFFLINE,
        /** YouTube answered with an error / unusable data, so live status is unknown. */
        API_ERROR,
        /** No API key was compiled into this build. */
        NOT_CONFIGURED,
        /** The channel could not be confirmed as the official News18 Bihar Jharkhand channel. */
        CHANNEL_MISMATCH
    }

    public final Status status;
    public final String videoId;
    public final String title;
    public final String detail;
    public final boolean quotaExceeded;

    private LiveCheckResult(Status status, String videoId, String title, String detail, boolean quotaExceeded) {
        this.status = status;
        this.videoId = videoId;
        this.title = title;
        this.detail = detail == null ? "" : detail;
        this.quotaExceeded = quotaExceeded;
    }

    public boolean isLive() {
        return status == Status.LIVE;
    }

    static LiveCheckResult live(String videoId, String title) {
        if (!VideoIds.isValid(videoId)) {
            throw new IllegalArgumentException("not a YouTube video id");
        }
        return new LiveCheckResult(Status.LIVE, videoId, title, "", false);
    }

    static LiveCheckResult notLive(String detail) {
        return new LiveCheckResult(Status.NOT_LIVE, null, null, detail, false);
    }

    static LiveCheckResult offline(String detail) {
        return new LiveCheckResult(Status.OFFLINE, null, null, detail, false);
    }

    static LiveCheckResult apiError(String detail, boolean quotaExceeded) {
        return new LiveCheckResult(Status.API_ERROR, null, null, detail, quotaExceeded);
    }

    public static LiveCheckResult notConfigured() {
        return new LiveCheckResult(Status.NOT_CONFIGURED, null, null, "No API key in this build", false);
    }

    static LiveCheckResult channelMismatch(String detail) {
        return new LiveCheckResult(Status.CHANNEL_MISMATCH, null, null, detail, false);
    }

    @Override
    public String toString() {
        return "LiveCheckResult{" + status + (videoId != null ? ", videoId=" + videoId : "")
                + (detail.isEmpty() ? "" : ", " + detail) + "}";
    }
}
