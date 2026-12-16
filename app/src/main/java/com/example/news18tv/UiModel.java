package com.example.news18tv;

/**
 * What the main screen shows. Pure data, no Android classes, so the wording rules are unit tested:
 * every state except a verified LIVE shows the exact unavailable message.
 */
public final class UiModel {

    public static final String UNAVAILABLE_MESSAGE = "NEWS18 LIVE IS CURRENTLY UNAVAILABLE";

    public enum Indicator { CHECKING, LIVE, OFF }

    public final Indicator indicator;
    public final String label;
    /** Large message under the indicator; empty when there is nothing to warn about. */
    public final String headline;
    /** Small availability line. */
    public final String detail;

    private UiModel(Indicator indicator, String label, String headline, String detail) {
        this.indicator = indicator;
        this.label = label;
        this.headline = headline;
        this.detail = detail;
    }

    public static UiModel checking() {
        return new UiModel(Indicator.CHECKING, "CHECKING", "", "Checking live status...");
    }

    public static UiModel youtubeMissing() {
        return new UiModel(Indicator.LIVE, "LIVE", "YOUTUBE APP NOT FOUND",
                "Install YouTube from the Play Store, then press OK.");
    }

    public static UiModel from(LiveCheckResult r) {
        switch (r.status) {
            case LIVE:
                return new UiModel(Indicator.LIVE, "LIVE", "",
                        "News18 Bihar Jharkhand is live now. Press OK to watch.");
            case NOT_LIVE:
                return new UiModel(Indicator.OFF, "NOT LIVE", UNAVAILABLE_MESSAGE,
                        "No live broadcast right now. Press OK to check again.");
            case OFFLINE:
                return new UiModel(Indicator.OFF, "NO CONNECTION", UNAVAILABLE_MESSAGE,
                        "Cannot reach YouTube. Check the TV's internet connection.");
            case NOT_CONFIGURED:
                return new UiModel(Indicator.OFF, "NOT SET UP", UNAVAILABLE_MESSAGE,
                        "App setup is incomplete (YouTube key missing).");
            case CHANNEL_MISMATCH:
                return new UiModel(Indicator.OFF, "NOT VERIFIED", UNAVAILABLE_MESSAGE,
                        "Could not confirm the official channel. Press OK to try again.");
            case API_ERROR:
            default:
                return new UiModel(Indicator.OFF, "UNKNOWN", UNAVAILABLE_MESSAGE,
                        r.quotaExceeded
                                ? "YouTube daily limit reached. Try again later."
                                : "Could not confirm live status. Press OK to try again.");
        }
    }
}
