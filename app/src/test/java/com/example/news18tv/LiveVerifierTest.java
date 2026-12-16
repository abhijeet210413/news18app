package com.example.news18tv;

import static com.example.news18tv.FakeYouTube.CHANNEL_ID;
import static com.example.news18tv.FakeYouTube.HANDLE;
import static com.example.news18tv.FakeYouTube.OTHER_CHANNEL_ID;
import static com.example.news18tv.FakeYouTube.video;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.net.ConnectException;
import java.net.SocketTimeoutException;
import java.net.UnknownHostException;

/**
 * Decision-logic tests against SIMULATED YouTube API responses (see FakeYouTube).
 * Numbered "REQ n" tests map to the six checks in the project brief.
 */
public class LiveVerifierTest {

    private static LiveVerifier verifier(FakeYouTube yt) {
        return new LiveVerifier(yt, HANDLE, "", true);
    }

    private static FakeYouTube baseline() {
        return new FakeYouTube().on("channels", FakeYouTube.officialChannel());
    }

    private static void assertNotLiveAndNoVideo(LiveCheckResult r, LiveCheckResult.Status expected) {
        assertEquals(expected, r.status);
        assertFalse(r.isLive());
        assertNull("A non-live result must never carry a video id", r.videoId);
    }

    // ---------------- REQ 1: an active official livestream is detected ----------------

    @Test
    public void req1_activeOfficialLivestream_isDetected_viaUploads() {
        FakeYouTube yt = baseline()
                .on("playlistItems", FakeYouTube.playlist("LIVEaaaaaa1"))
                .on("videos", FakeYouTube.videos(video().json()));
        LiveCheckResult r = verifier(yt).verify();
        assertEquals(LiveCheckResult.Status.LIVE, r.status);
        assertEquals("LIVEaaaaaa1", r.videoId);
        assertFalse("cheap path must not spend search quota", yt.calls.contains("search"));
    }

    @Test
    public void req1_activeOfficialLivestream_isDetected_viaSearchFallback() {
        // Uploads page has only old recordings; the long-running 24x7 stream is found by search.
        FakeYouTube yt = baseline()
                .on("playlistItems", FakeYouTube.playlist("OLDrecord01"))
                .on("search", FakeYouTube.searchResult("LIVEaaaaaa1"))
                .on("videos", null);
        // videos is called twice with different ids; answer with both items, the rules sort them out
        yt.on("videos", FakeYouTube.videos(
                video().id("OLDrecord01").broadcast("none").end("2026-11-02T00:00:00Z").json(),
                video().json()));
        LiveCheckResult r = verifier(yt).verify();
        assertEquals(LiveCheckResult.Status.LIVE, r.status);
        assertEquals("LIVEaaaaaa1", r.videoId);
    }

    // ---------------- REQ 2: an old recorded video is rejected ----------------

    @Test
    public void req2_oldRecordedLivestream_isRejected_evenIfTitleSaysLive() {
        FakeYouTube yt = baseline()
                .on("playlistItems", FakeYouTube.playlist("OLDrecord01"))
                .on("videos", FakeYouTube.videos(video().id("OLDrecord01")
                        .title("LIVE: News18 Bihar Jharkhand 24x7 LIVE TV")
                        .broadcast("none").end("2026-11-02T10:00:00Z").json()));
        assertNotLiveAndNoVideo(verifier(yt).verify(), LiveCheckResult.Status.NOT_LIVE);
    }

    @Test
    public void req2_endedBroadcastWronglyFlaggedLive_isRejected() {
        FakeYouTube yt = baseline()
                .on("playlistItems", FakeYouTube.playlist("OLDrecord01"))
                .on("videos", FakeYouTube.videos(video().id("OLDrecord01")
                        .broadcast("live").end("2026-11-02T10:00:00Z").json()));
        assertNotLiveAndNoVideo(verifier(yt).verify(), LiveCheckResult.Status.NOT_LIVE);
    }

    // ---------------- REQ 3: an ordinary uploaded video is rejected ----------------

    @Test
    public void req3_ordinaryUpload_isRejected_evenIfTitleSaysLive() {
        FakeYouTube yt = baseline()
                .on("playlistItems", FakeYouTube.playlist("UPLOAD00001"))
                .on("videos", FakeYouTube.videos(video().id("UPLOAD00001")
                        .title("LIVE LIVE LIVE - Bihar news LIVE").broadcast("none").noLiveDetails().json()));
        assertNotLiveAndNoVideo(verifier(yt).verify(), LiveCheckResult.Status.NOT_LIVE);
    }

    @Test
    public void req3_ordinaryUploadMislabelledLive_withoutLiveDetails_isRejected() {
        FakeYouTube yt = baseline()
                .on("playlistItems", FakeYouTube.playlist("UPLOAD00001"))
                .on("videos", FakeYouTube.videos(video().id("UPLOAD00001").broadcast("live").noLiveDetails().json()));
        assertNotLiveAndNoVideo(verifier(yt).verify(), LiveCheckResult.Status.NOT_LIVE);
    }

    // ---------------- REQ 4: nothing live => unavailable message ----------------

    @Test
    public void req4_noLiveStream_givesUnavailableStateAndExactMessage() {
        FakeYouTube yt = baseline()
                .on("playlistItems", FakeYouTube.playlist("UPLOAD00001"))
                .on("search", "{\"items\":[]}")
                .on("videos", FakeYouTube.videos(video().id("UPLOAD00001").broadcast("none").noLiveDetails().json()));
        LiveCheckResult r = verifier(yt).verify();
        assertNotLiveAndNoVideo(r, LiveCheckResult.Status.NOT_LIVE);
        assertEquals("NEWS18 LIVE IS CURRENTLY UNAVAILABLE", UiModel.from(r).headline);
    }

    @Test
    public void req4_everyStateExceptVerifiedLive_showsTheExactUnavailableMessage() {
        LiveCheckResult[] notLive = {
                LiveCheckResult.notLive("x"), LiveCheckResult.offline("x"), LiveCheckResult.apiError("x", false),
                LiveCheckResult.apiError("x", true), LiveCheckResult.notConfigured(), LiveCheckResult.channelMismatch("x")
        };
        for (LiveCheckResult r : notLive) {
            UiModel m = UiModel.from(r);
            assertEquals(r.toString(), UiModel.UNAVAILABLE_MESSAGE, m.headline);
            assertEquals(UiModel.Indicator.OFF, m.indicator);
        }
        assertEquals(UiModel.Indicator.LIVE, UiModel.from(LiveCheckResult.live("LIVEaaaaaa1", "t")).indicator);
        assertEquals("", UiModel.from(LiveCheckResult.live("LIVEaaaaaa1", "t")).headline);
    }

    // ---------------- Extra live-only guards ----------------

    @Test
    public void upcomingBroadcast_isRejected() {
        FakeYouTube yt = baseline()
                .on("playlistItems", FakeYouTube.playlist("SOON0000001"))
                .on("videos", FakeYouTube.videos(video().id("SOON0000001").broadcast("upcoming").start(null).json()));
        assertNotLiveAndNoVideo(verifier(yt).verify(), LiveCheckResult.Status.NOT_LIVE);
    }

    @Test
    public void liveStreamOfAnotherChannel_isRejected() {
        FakeYouTube yt = baseline()
                .on("playlistItems", FakeYouTube.playlist("FAKE0000001"))
                .on("search", FakeYouTube.searchResult("FAKE0000001"))
                .on("videos", FakeYouTube.videos(video().id("FAKE0000001").channel(OTHER_CHANNEL_ID)
                        .title("News18 Bihar Jharkhand LIVE (re-stream)").json()));
        assertNotLiveAndNoVideo(verifier(yt).verify(), LiveCheckResult.Status.NOT_LIVE);
    }

    @Test
    public void privateOrUnlistedLive_isRejected() {
        for (String privacy : new String[]{"private", "unlisted"}) {
            FakeYouTube yt = baseline()
                    .on("playlistItems", FakeYouTube.playlist("LIVEaaaaaa1"))
                    .on("videos", FakeYouTube.videos(video().privacy(privacy).json()));
            assertNotLiveAndNoVideo(verifier(yt).verify(), LiveCheckResult.Status.NOT_LIVE);
        }
    }

    @Test
    public void premiereWithFixedDuration_isRejected_whenStrict_andAcceptedOnlyIfStrictIsOff() {
        FakeYouTube yt = baseline()
                .on("playlistItems", FakeYouTube.playlist("LIVEaaaaaa1"))
                .on("videos", FakeYouTube.videos(video().duration("PT1H2M3S").json()));
        assertNotLiveAndNoVideo(new LiveVerifier(yt, HANDLE, "", true).verify(), LiveCheckResult.Status.NOT_LIVE);
        assertTrue(new LiveVerifier(yt, HANDLE, "", false).verify().isLive());
    }

    @Test
    public void malformedItems_areNeverLive() {
        FakeYouTube yt = baseline()
                .on("playlistItems", FakeYouTube.playlist("LIVEaaaaaa1"))
                .on("videos", "{\"items\":[{\"id\":\"short\"},{\"id\":\"LIVEaaaaaa1\"},42,null,{\"snippet\":7}]}");
        assertNotLiveAndNoVideo(verifier(yt).verify(), LiveCheckResult.Status.NOT_LIVE);
    }

    @Test
    public void prefersTheLongestRunning247Feed_overALaterSpecialEvent() {
        FakeYouTube yt = baseline()
                .on("playlistItems", FakeYouTube.playlist("EVENT000001", "LIVEaaaaaa1"))
                .on("videos", FakeYouTube.videos(
                        video().id("EVENT000001").title("Special: result day").start("2026-12-16T03:00:00Z").viewers("999999").json(),
                        video().id("LIVEaaaaaa1").start("2026-10-01T00:00:00Z").viewers("1000").json()));
        assertEquals("LIVEaaaaaa1", verifier(yt).verify().videoId);
    }

    // ---------------- Livestream ending: nothing is remembered ----------------

    @Test
    public void streamThatEnds_isNotServedFromMemory_onTheNextCheck() {
        FakeYouTube yt = baseline()
                .on("playlistItems", FakeYouTube.playlist("LIVEaaaaaa1"))
                .on("videos", FakeYouTube.videos(video().json()));
        LiveVerifier v = verifier(yt);
        assertTrue(v.verify().isLive());

        yt.on("videos", FakeYouTube.videos(video().broadcast("none").end("2026-12-16T09:00:00Z").json()));
        yt.on("search", "{\"items\":[]}");
        assertNotLiveAndNoVideo(v.verify(), LiveCheckResult.Status.NOT_LIVE);
    }

    @Test
    public void everyVerification_rechecksVideoStatus_andOnlyChannelIsCached() {
        FakeYouTube yt = baseline()
                .on("playlistItems", FakeYouTube.playlist("LIVEaaaaaa1"))
                .on("videos", FakeYouTube.videos(video().json()));
        LiveVerifier v = verifier(yt);
        v.verify();
        v.verify();
        assertEquals(1, count(yt, "channels"));
        assertEquals(2, count(yt, "videos"));
    }

    // ---------------- Failures never become "live" ----------------

    @Test
    public void noInternet_isOffline() {
        Object[] errors = {new UnknownHostException("x"), new ConnectException("x"), new SocketTimeoutException("x")};
        for (Object e : errors) {
            FakeYouTube yt = new FakeYouTube().on("channels", e);
            assertNotLiveAndNoVideo(verifier(yt).verify(), LiveCheckResult.Status.OFFLINE);
        }
    }

    @Test
    public void connectionLostMidway_isOffline() {
        FakeYouTube yt = baseline().on("playlistItems", FakeYouTube.playlist("LIVEaaaaaa1"))
                .on("videos", new UnknownHostException("gone"));
        assertNotLiveAndNoVideo(verifier(yt).verify(), LiveCheckResult.Status.OFFLINE);
    }

    @Test
    public void apiError_isApiError_notLive() {
        FakeYouTube yt = new FakeYouTube().on("channels", new ApiException(500, "backendError", "boom"));
        assertNotLiveAndNoVideo(verifier(yt).verify(), LiveCheckResult.Status.API_ERROR);
    }

    @Test
    public void invalidKey_isApiError_notLive() {
        FakeYouTube yt = new FakeYouTube().on("channels", new ApiException(400, "keyInvalid", "bad key"));
        LiveCheckResult r = verifier(yt).verify();
        assertNotLiveAndNoVideo(r, LiveCheckResult.Status.API_ERROR);
        assertFalse(r.quotaExceeded);
    }

    @Test
    public void quotaExceeded_isFlagged_notLive() {
        FakeYouTube yt = new FakeYouTube().on("channels", new ApiException(403, "quotaExceeded", "quota"));
        LiveCheckResult r = verifier(yt).verify();
        assertNotLiveAndNoVideo(r, LiveCheckResult.Status.API_ERROR);
        assertTrue(r.quotaExceeded);
    }

    @Test
    public void garbageJson_isApiError_notLive() {
        for (String body : new String[]{"<html>captive portal</html>", "", "[]", "{\"items\":\"nope\"}"}) {
            FakeYouTube yt = new FakeYouTube().on("channels", body);
            LiveCheckResult r = verifier(yt).verify();
            assertFalse(body, r.isLive());
            assertNull(r.videoId);
        }
    }

    @Test
    public void uploadsPathFails_searchPathStillVerifiesProperly() {
        FakeYouTube yt = baseline()
                .on("playlistItems", new ApiException(500, "backendError", "x"))
                .on("search", FakeYouTube.searchResult("LIVEaaaaaa1"))
                .on("videos", FakeYouTube.videos(video().json()));
        assertEquals("LIVEaaaaaa1", verifier(yt).verify().videoId);
    }

    @Test
    public void bothDiscoveryPathsFail_isApiError_notLive() {
        FakeYouTube yt = baseline()
                .on("playlistItems", new ApiException(500, "backendError", "x"))
                .on("search", new ApiException(403, "quotaExceeded", "quota"));
        LiveCheckResult r = verifier(yt).verify();
        assertNotLiveAndNoVideo(r, LiveCheckResult.Status.API_ERROR);
        assertTrue(r.quotaExceeded);
    }

    // ---------------- Incorrect channel results ----------------

    @Test
    public void handleNotFound_isChannelMismatch() {
        FakeYouTube yt = new FakeYouTube().on("channels", "{\"items\":[]}");
        assertNotLiveAndNoVideo(verifier(yt).verify(), LiveCheckResult.Status.CHANNEL_MISMATCH);
    }

    @Test
    public void handleResolvesToDifferentChannelThanPinned_isChannelMismatch() {
        FakeYouTube yt = new FakeYouTube().on("channels", FakeYouTube.channel(OTHER_CHANNEL_ID, HANDLE));
        LiveVerifier v = new LiveVerifier(yt, HANDLE, CHANNEL_ID, true);
        assertNotLiveAndNoVideo(v.verify(), LiveCheckResult.Status.CHANNEL_MISMATCH);
    }

    @Test
    public void channelWithDifferentCustomUrl_isChannelMismatch() {
        FakeYouTube yt = new FakeYouTube().on("channels", FakeYouTube.channel(CHANNEL_ID, "@somebodyelse"));
        assertNotLiveAndNoVideo(verifier(yt).verify(), LiveCheckResult.Status.CHANNEL_MISMATCH);
    }

    @Test
    public void pinnedChannelMatching_works() {
        FakeYouTube yt = baseline()
                .on("playlistItems", FakeYouTube.playlist("LIVEaaaaaa1"))
                .on("videos", FakeYouTube.videos(video().json()));
        assertTrue(new LiveVerifier(yt, HANDLE, CHANNEL_ID, true).verify().isLive());
    }

    // ---------------- Misc ----------------

    @Test
    public void videoIdValidation() {
        assertTrue(VideoIds.isValid("dQw4w9WgXcQ"));
        assertTrue(VideoIds.isValid("a-b_c-d_e-f"));
        assertFalse(VideoIds.isValid(null));
        assertFalse(VideoIds.isValid(""));
        assertFalse(VideoIds.isValid("short"));
        assertFalse(VideoIds.isValid("dQw4w9WgXcQ&x=1"));
        assertFalse(VideoIds.isValid("dQw4w9WgXc!"));
    }

    @Test(expected = IllegalArgumentException.class)
    public void liveResultCannotBeBuiltWithoutAValidVideoId() {
        LiveCheckResult.live("nope", "t");
    }

    private static int count(FakeYouTube yt, String endpoint) {
        int n = 0;
        for (String c : yt.calls) {
            if (c.equals(endpoint)) n++;
        }
        return n;
    }
}
