package com.example.news18tv;

import java.io.IOException;
import java.util.Map;

/**
 * Minimal abstraction over "call the YouTube Data API v3".
 *
 * Kept free of Android classes so the live-verification logic can be unit tested on a plain JVM.
 */
public interface HttpTransport {

    /**
     * @param endpoint e.g. "videos", "channels", "playlistItems", "search"
     * @param params   query parameters WITHOUT the API key (the transport adds credentials)
     * @return the raw JSON body of a successful (HTTP 200) response
     * @throws IOException  network-level failure (no connection, DNS, timeout, truncated body ...)
     * @throws ApiException the server answered, but with an error status
     */
    String get(String endpoint, Map<String, String> params) throws IOException, ApiException;
}
