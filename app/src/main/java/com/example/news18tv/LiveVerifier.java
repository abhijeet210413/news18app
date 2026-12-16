package com.example.news18tv;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import com.google.gson.JsonParser;

import java.io.IOException;
import java.net.ConnectException;
import java.net.NoRouteToHostException;
import java.net.SocketTimeoutException;
import java.net.UnknownHostException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Finds the official channel's currently running live broadcast using only the YouTube Data API v3
 * (no page scraping), and proves it is live before anything is opened.
 *
 * Discovery (cheap first, 1 quota unit per call):
 *   1. channels.list forHandle      -> channel id (+ confirms it is the official handle)
 *   2. playlistItems.list (uploads) -> recent video ids of that channel
 *   3. videos.list                  -> full details, judged by {@link LiveRules}
 * Fallback only if step 2/3 find nothing (100 quota units):
 *   4. search.list eventType=live   -> candidate ids, judged by the very same {@link LiveRules}
 *
 * Search results are only ever used as CANDIDATES; nothing is trusted until videos.list confirms it.
 *
 * What is cached: the channel id (permanent). What is NEVER cached: any video id.
 * This method never throws and only returns {@code LIVE} with a video id that passed every rule.
 *
 * Not thread-safe: call from one background thread at a time.
 */
public final class LiveVerifier {

    private static final int MAX_IDS_PER_VIDEOS_CALL = 50;

    private final HttpTransport http;
    private final String handle;
    private final String pinnedChannelId;
    private final boolean strictDuration;

    private String verifiedChannelId;
    private String uploadsPlaylistId;

    /**
     * @param handle          e.g. "@news18biharjharkhand"
     * @param pinnedChannelId optional "UC..." id; if non-empty the handle MUST resolve to exactly this id
     * @param strictDuration  reject broadcasts that have a fixed duration (pre-recorded Premieres)
     */
    public LiveVerifier(HttpTransport http, String handle, String pinnedChannelId, boolean strictDuration) {
        this.http = http;
        this.handle = normalizeHandle(handle);
        this.pinnedChannelId = pinnedChannelId == null ? "" : pinnedChannelId.trim();
        this.strictDuration = strictDuration;
    }

    public LiveCheckResult verify() {
        try {
            return doVerify();
        } catch (ChannelMismatchException e) {
            return LiveCheckResult.channelMismatch(e.getMessage());
        } catch (UnknownHostException | ConnectException | NoRouteToHostException | SocketTimeoutException e) {
            return LiveCheckResult.offline(e.getClass().getSimpleName());
        } catch (ApiException e) {
            return LiveCheckResult.apiError("HTTP " + e.httpStatus + " " + e.reason, e.isQuotaExceeded());
        } catch (IOException e) {
            return LiveCheckResult.apiError("I/O: " + e.getClass().getSimpleName(), false);
        } catch (JsonParseException | IllegalStateException | ClassCastException e) {
            return LiveCheckResult.apiError("Unreadable API response", false);
        } catch (RuntimeException e) {
            // Whatever went wrong, the answer is "unknown" - never "live".
            return LiveCheckResult.apiError("Unexpected: " + e.getClass().getSimpleName(), false);
        }
    }

    // ------------------------------------------------------------------------------------------

    private LiveCheckResult doVerify() throws IOException, ApiException, ChannelMismatchException {
        ensureChannel();

        Candidate best = null;
        try {
            best = pickBest(judge(uploadsCandidateIds()));
        } catch (ApiException uploadsPathFailed) {
            // Try the independent search path before giving up. If that also fails it throws.
        }
        if (best == null) {
            best = pickBest(judge(searchCandidateIds()));
        }

        if (best == null) {
            return LiveCheckResult.notLive("No verified live broadcast on the official channel");
        }
        return LiveCheckResult.live(best.videoId, best.title);
    }

    private void ensureChannel() throws IOException, ApiException, ChannelMismatchException {
        if (verifiedChannelId != null) {
            return;
        }
        Map<String, String> p = new LinkedHashMap<>();
        p.put("part", "id,snippet,contentDetails");
        p.put("forHandle", handle);
        JsonObject root = parse(http.get("channels", p));
        JsonArray items = array(root, "items");
        if (items == null || items.size() == 0) {
            throw new ChannelMismatchException("Handle " + handle + " not found");
        }
        JsonObject channel = items.get(0).getAsJsonObject();
        String id = LiveRules.string(channel, "id");
        if (id.isEmpty()) {
            throw new ChannelMismatchException("Channel id missing");
        }
        if (!pinnedChannelId.isEmpty() && !pinnedChannelId.equals(id)) {
            throw new ChannelMismatchException("Handle resolved to an unexpected channel");
        }
        JsonObject snippet = LiveRules.object(channel, "snippet");
        String customUrl = LiveRules.string(snippet, "customUrl");
        if (!customUrl.isEmpty() && !normalizeHandle(customUrl).equalsIgnoreCase(handle)) {
            throw new ChannelMismatchException("Channel handle does not match");
        }
        String uploads = "";
        JsonObject content = LiveRules.object(channel, "contentDetails");
        JsonObject related = LiveRules.object(content, "relatedPlaylists");
        if (related != null) {
            uploads = LiveRules.string(related, "uploads");
        }
        if (uploads.isEmpty() && id.startsWith("UC")) {
            uploads = "UU" + id.substring(2); // documented relation between channel id and uploads playlist
        }
        uploadsPlaylistId = uploads;
        verifiedChannelId = id; // set last: only a fully verified channel is cached
    }

    private Set<String> uploadsCandidateIds() throws IOException, ApiException {
        Set<String> ids = new LinkedHashSet<>();
        if (uploadsPlaylistId == null || uploadsPlaylistId.isEmpty()) {
            return ids;
        }
        Map<String, String> p = new LinkedHashMap<>();
        p.put("part", "contentDetails");
        p.put("playlistId", uploadsPlaylistId);
        p.put("maxResults", "50");
        JsonArray items = array(parse(http.get("playlistItems", p)), "items");
        if (items != null) {
            for (JsonElement e : items) {
                if (e.isJsonObject()) {
                    String id = LiveRules.string(LiveRules.object(e.getAsJsonObject(), "contentDetails"), "videoId");
                    if (VideoIds.isValid(id)) {
                        ids.add(id);
                    }
                }
            }
        }
        return ids;
    }

    private Set<String> searchCandidateIds() throws IOException, ApiException {
        Set<String> ids = new LinkedHashSet<>();
        Map<String, String> p = new LinkedHashMap<>();
        p.put("part", "id");
        p.put("channelId", verifiedChannelId);
        p.put("eventType", "live");
        p.put("type", "video");
        p.put("maxResults", "10");
        JsonArray items = array(parse(http.get("search", p)), "items");
        if (items != null) {
            for (JsonElement e : items) {
                if (e.isJsonObject()) {
                    String id = LiveRules.string(LiveRules.object(e.getAsJsonObject(), "id"), "videoId");
                    if (VideoIds.isValid(id)) {
                        ids.add(id);
                    }
                }
            }
        }
        return ids;
    }

    /** Runs every candidate through videos.list and keeps only those that pass all live rules. */
    private List<Candidate> judge(Set<String> candidateIds) throws IOException, ApiException {
        List<Candidate> live = new ArrayList<>();
        List<String> all = new ArrayList<>(candidateIds);
        for (int from = 0; from < all.size(); from += MAX_IDS_PER_VIDEOS_CALL) {
            List<String> chunk = all.subList(from, Math.min(all.size(), from + MAX_IDS_PER_VIDEOS_CALL));
            Map<String, String> p = new LinkedHashMap<>();
            p.put("part", "snippet,liveStreamingDetails,status,contentDetails");
            p.put("id", join(chunk));
            JsonArray items = array(parse(http.get("videos", p)), "items");
            if (items == null) {
                continue;
            }
            for (JsonElement e : items) {
                if (!e.isJsonObject()) {
                    continue;
                }
                JsonObject item = e.getAsJsonObject();
                if (LiveRules.evaluate(item, verifiedChannelId, strictDuration) == LiveRules.Verdict.GENUINE_LIVE) {
                    JsonObject snippet = LiveRules.object(item, "snippet");
                    JsonObject details = LiveRules.object(item, "liveStreamingDetails");
                    live.add(new Candidate(
                            LiveRules.string(item, "id"),
                            LiveRules.string(snippet, "title"),
                            LiveRules.string(details, "actualStartTime"),
                            parseLong(LiveRules.string(details, "concurrentViewers"))));
                }
            }
        }
        return live;
    }

    /**
     * Prefer the 24x7 television feed: it is the longest-running live broadcast (earliest actual start),
     * whereas programmes and special events start later. Ties go to the larger audience.
     */
    private static Candidate pickBest(List<Candidate> live) {
        Candidate best = null;
        for (Candidate c : live) {
            if (best == null) {
                best = c;
                continue;
            }
            int byStart = c.startTime.compareTo(best.startTime); // ISO-8601 UTC strings sort chronologically
            if (byStart < 0 || (byStart == 0 && c.viewers > best.viewers)) {
                best = c;
            }
        }
        return best;
    }

    // ---- helpers ----

    private static JsonObject parse(String body) {
        JsonElement e = JsonParser.parseString(body);
        if (!e.isJsonObject()) {
            throw new JsonParseException("not an object");
        }
        return e.getAsJsonObject();
    }

    private static JsonArray array(JsonObject o, String key) {
        JsonElement e = o.get(key);
        return (e != null && e.isJsonArray()) ? e.getAsJsonArray() : null;
    }

    private static String join(List<String> ids) {
        StringBuilder sb = new StringBuilder();
        for (String id : ids) {
            if (sb.length() > 0) {
                sb.append(',');
            }
            sb.append(id);
        }
        return sb.toString();
    }

    private static long parseLong(String s) {
        try {
            return Long.parseLong(s);
        } catch (NumberFormatException e) {
            return 0L;
        }
    }

    private static String normalizeHandle(String h) {
        String t = h == null ? "" : h.trim();
        return t.startsWith("@") ? t : "@" + t;
    }

    private static final class Candidate {
        final String videoId;
        final String title;
        final String startTime;
        final long viewers;

        Candidate(String videoId, String title, String startTime, long viewers) {
            this.videoId = videoId;
            this.title = title;
            this.startTime = startTime;
            this.viewers = viewers;
        }
    }

    private static final class ChannelMismatchException extends Exception {
        ChannelMismatchException(String message) {
            super(message);
        }
    }
}
