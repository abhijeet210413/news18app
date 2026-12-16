package com.example.news18tv;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.Map;

import javax.net.ssl.HttpsURLConnection;

/**
 * Calls the official YouTube Data API v3 over HTTPS. This is the only network code in the app.
 *
 * If the API key is restricted to this Android app (recommended), Google requires the app's package
 * name and signing-certificate SHA-1 in the X-Android-Package / X-Android-Cert headers.
 */
public final class YouTubeHttpTransport implements HttpTransport {

    private static final String BASE = "https://www.googleapis.com/youtube/v3/";
    private static final int CONNECT_TIMEOUT_MS = 8_000;
    private static final int READ_TIMEOUT_MS = 10_000;
    private static final int MAX_BODY_BYTES = 2 * 1024 * 1024;

    private final String apiKey;
    private final String packageName;
    private final String certSha1;

    public YouTubeHttpTransport(String apiKey, String packageName, String certSha1) {
        this.apiKey = apiKey;
        this.packageName = packageName;
        this.certSha1 = certSha1;
    }

    @Override
    public String get(String endpoint, Map<String, String> params) throws IOException, ApiException {
        StringBuilder url = new StringBuilder(BASE).append(endpoint).append('?');
        for (Map.Entry<String, String> e : params.entrySet()) {
            url.append(URLEncoder.encode(e.getKey(), "UTF-8")).append('=')
                    .append(URLEncoder.encode(e.getValue(), "UTF-8")).append('&');
        }
        url.append("key=").append(URLEncoder.encode(apiKey, "UTF-8"));

        HttpsURLConnection conn = (HttpsURLConnection) new URL(url.toString()).openConnection();
        try {
            conn.setRequestMethod("GET");
            conn.setConnectTimeout(CONNECT_TIMEOUT_MS);
            conn.setReadTimeout(READ_TIMEOUT_MS);
            conn.setUseCaches(false);
            conn.setRequestProperty("Accept", "application/json");
            if (!packageName.isEmpty() && !certSha1.isEmpty()) {
                conn.setRequestProperty("X-Android-Package", packageName);
                conn.setRequestProperty("X-Android-Cert", certSha1);
            }

            int code = conn.getResponseCode();
            if (code == HttpURLConnection.HTTP_OK) {
                return read(conn.getInputStream());
            }
            String body = "";
            try {
                InputStream err = conn.getErrorStream();
                if (err != null) {
                    body = read(err);
                }
            } catch (IOException ignored) {
                // keep the status code only
            }
            throw new ApiException(code, errorReason(body), "HTTP " + code);
        } finally {
            conn.disconnect();
        }
    }

    private static String read(InputStream in) throws IOException {
        try (InputStream is = in) {
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            byte[] buf = new byte[8192];
            int n;
            while ((n = is.read(buf)) != -1) {
                out.write(buf, 0, n);
                if (out.size() > MAX_BODY_BYTES) {
                    throw new IOException("response too large");
                }
            }
            return out.toString(StandardCharsets.UTF_8.name());
        }
    }

    /** Extracts error.errors[0].reason from a Google API error body; "" if it cannot be read. */
    private static String errorReason(String body) {
        try {
            JsonElement root = JsonParser.parseString(body);
            JsonObject error = LiveRules.object(root.getAsJsonObject(), "error");
            if (error != null && error.has("errors") && error.get("errors").isJsonArray()
                    && error.getAsJsonArray("errors").size() > 0) {
                return LiveRules.string(error.getAsJsonArray("errors").get(0).getAsJsonObject(), "reason");
            }
        } catch (RuntimeException ignored) {
            // not JSON
        }
        return "";
    }
}
