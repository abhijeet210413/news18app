package com.example.news18tv;

import static com.example.news18tv.FakeYouTube.CHANNEL_ID;
import static com.example.news18tv.FakeYouTube.OTHER_CHANNEL_ID;
import static com.example.news18tv.FakeYouTube.video;
import static org.junit.Assert.assertEquals;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import org.junit.Test;

/** Each rule on its own, asserting the specific reason a video is accepted or rejected. */
public class LiveRulesTest {

    private static LiveRules.Verdict judge(FakeYouTube.Video v) {
        JsonObject item = JsonParser.parseString(v.json()).getAsJsonObject();
        return LiveRules.evaluate(item, CHANNEL_ID, true);
    }

    @Test
    public void genuineLive_passes() {
        assertEquals(LiveRules.Verdict.GENUINE_LIVE, judge(video()));
    }

    @Test
    public void wrongChannel() {
        assertEquals(LiveRules.Verdict.WRONG_CHANNEL, judge(video().channel(OTHER_CHANNEL_ID)));
    }

    @Test
    public void ordinaryUpload_hasNoLiveDetails() {
        assertEquals(LiveRules.Verdict.NO_LIVE_DETAILS, judge(video().broadcast("none").noLiveDetails()));
        assertEquals(LiveRules.Verdict.NO_LIVE_DETAILS, judge(video().broadcast("live").noLiveDetails()));
    }

    @Test
    public void recording_hasEndTime() {
        assertEquals(LiveRules.Verdict.ENDED, judge(video().broadcast("none").end("2026-11-02T00:00:00Z")));
        assertEquals(LiveRules.Verdict.ENDED, judge(video().broadcast("live").end("2026-11-02T00:00:00Z")));
    }

    @Test
    public void upcoming() {
        assertEquals(LiveRules.Verdict.UPCOMING, judge(video().broadcast("upcoming").start(null)));
    }

    @Test
    public void notLiveNow_whenFlagIsNone_orNeverStarted() {
        assertEquals(LiveRules.Verdict.NOT_LIVE_NOW, judge(video().broadcast("none")));
        assertEquals(LiveRules.Verdict.NOT_LIVE_NOW, judge(video().broadcast("live").start(null)));
    }

    @Test
    public void notPublic() {
        assertEquals(LiveRules.Verdict.NOT_PUBLIC, judge(video().privacy("unlisted")));
    }

    @Test
    public void fixedDuration() {
        assertEquals(LiveRules.Verdict.HAS_FIXED_DURATION, judge(video().duration("PT45M")));
        assertEquals(LiveRules.Verdict.GENUINE_LIVE, judge(video().duration("PT0S")));
    }

    @Test
    public void malformed() {
        assertEquals(LiveRules.Verdict.MALFORMED, judge(video().id("bad")));
        assertEquals(LiveRules.Verdict.MALFORMED,
                LiveRules.evaluate(JsonParser.parseString("{\"id\":\"LIVEaaaaaa1\"}").getAsJsonObject(), CHANNEL_ID, true));
        assertEquals(LiveRules.Verdict.MALFORMED, LiveRules.evaluate(null, CHANNEL_ID, true));
        assertEquals(LiveRules.Verdict.MALFORMED,
                LiveRules.evaluate(JsonParser.parseString(video().json()).getAsJsonObject(), "", true));
    }
}
