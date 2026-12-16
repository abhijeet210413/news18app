package com.example.news18tv;

import java.io.IOException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * A scripted stand-in for the YouTube Data API. It returns canned JSON in the exact shape the real
 * API uses. It is a SIMULATION: tests built on it prove the decision logic, not that YouTube behaves
 * this way today.
 */
final class FakeYouTube implements HttpTransport {

    static final String CHANNEL_ID = "UCofficial00000000000000";
    static final String OTHER_CHANNEL_ID = "UCsomeoneElse000000000000";
    static final String HANDLE = "@news18biharjharkhand";

    private final Map<String, Object> responses = new HashMap<>(); // String body, IOException or ApiException
    final List<String> calls = new ArrayList<>();

    FakeYouTube on(String endpoint, Object bodyOrException) {
        responses.put(endpoint, bodyOrException);
        return this;
    }

    @Override
    public String get(String endpoint, Map<String, String> params) throws IOException, ApiException {
        calls.add(endpoint);
        Object r = responses.get(endpoint);
        if (r == null) {
            return "{\"items\":[]}";
        }
        if (r instanceof IOException) {
            throw (IOException) r;
        }
        if (r instanceof ApiException) {
            throw (ApiException) r;
        }
        return (String) r;
    }

    // ---------- JSON builders ----------

    static String channel(String id, String customUrl) {
        return "{\"items\":[{\"id\":\"" + id + "\",\"snippet\":{\"customUrl\":\"" + customUrl + "\"},"
                + "\"contentDetails\":{\"relatedPlaylists\":{\"uploads\":\"UU" + id.substring(2) + "\"}}}]}";
    }

    static String officialChannel() {
        return channel(CHANNEL_ID, HANDLE);
    }

    static String playlist(String... videoIds) {
        StringBuilder sb = new StringBuilder("{\"items\":[");
        for (int i = 0; i < videoIds.length; i++) {
            if (i > 0) sb.append(',');
            sb.append("{\"contentDetails\":{\"videoId\":\"").append(videoIds[i]).append("\"}}");
        }
        return sb.append("]}").toString();
    }

    static String searchResult(String... videoIds) {
        StringBuilder sb = new StringBuilder("{\"items\":[");
        for (int i = 0; i < videoIds.length; i++) {
            if (i > 0) sb.append(',');
            sb.append("{\"id\":{\"kind\":\"youtube#video\",\"videoId\":\"").append(videoIds[i]).append("\"}}");
        }
        return sb.append("]}").toString();
    }

    static String videos(String... items) {
        return "{\"items\":[" + String.join(",", items) + "]}";
    }

    /** Builder for one videos.list item. Defaults describe a perfect, genuine live broadcast. */
    static final class Video {
        String id = "LIVEaaaaaa1";
        String channelId = CHANNEL_ID;
        String title = "News18 Bihar Jharkhand LIVE TV";
        String liveBroadcastContent = "live";
        String actualStart = "2026-11-01T00:00:00Z";
        String actualEnd = null;
        boolean hasLiveDetails = true;
        String privacy = "public";
        String duration = "P0D";
        String viewers = "12345";

        Video id(String v) { id = v; return this; }
        Video channel(String v) { channelId = v; return this; }
        Video title(String v) { title = v; return this; }
        Video broadcast(String v) { liveBroadcastContent = v; return this; }
        Video start(String v) { actualStart = v; return this; }
        Video end(String v) { actualEnd = v; return this; }
        Video noLiveDetails() { hasLiveDetails = false; return this; }
        Video privacy(String v) { privacy = v; return this; }
        Video duration(String v) { duration = v; return this; }
        Video viewers(String v) { viewers = v; return this; }

        String json() {
            StringBuilder sb = new StringBuilder();
            sb.append("{\"id\":\"").append(id).append("\",");
            sb.append("\"snippet\":{\"channelId\":\"").append(channelId).append("\",\"title\":\"")
                    .append(title).append("\",\"liveBroadcastContent\":\"").append(liveBroadcastContent).append("\"},");
            if (hasLiveDetails) {
                sb.append("\"liveStreamingDetails\":{");
                if (actualStart != null) sb.append("\"actualStartTime\":\"").append(actualStart).append("\",");
                if (actualEnd != null) sb.append("\"actualEndTime\":\"").append(actualEnd).append("\",");
                sb.append("\"concurrentViewers\":\"").append(viewers).append("\"},");
            }
            sb.append("\"status\":{\"privacyStatus\":\"").append(privacy).append("\"},");
            sb.append("\"contentDetails\":{\"duration\":\"").append(duration).append("\"}}");
            return sb.toString();
        }
    }

    static Video video() {
        return new Video();
    }
}
