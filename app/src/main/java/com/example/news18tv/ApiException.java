package com.example.news18tv;

/** The YouTube API answered, but with a non-200 status. */
public class ApiException extends Exception {

    public final int httpStatus;
    /** First "reason" from the Google error body (e.g. quotaExceeded, keyInvalid), or "" if unknown. */
    public final String reason;

    public ApiException(int httpStatus, String reason, String message) {
        super(message);
        this.httpStatus = httpStatus;
        this.reason = reason == null ? "" : reason;
    }

    public boolean isQuotaExceeded() {
        return "quotaExceeded".equals(reason)
                || "dailyLimitExceeded".equals(reason)
                || "rateLimitExceeded".equals(reason);
    }
}
