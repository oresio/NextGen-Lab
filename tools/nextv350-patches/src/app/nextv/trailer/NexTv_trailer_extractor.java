package app.nextv.trailer;

import android.util.Log;
import org.json.JSONArray;
import org.json.JSONObject;
import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * NexTv-owned YouTube InnerTube extractor for the NexTv trailer runtime.
 * Uses only Android's HttpURLConnection and org.json; call from a worker thread.
 * The extraction region is fixed to en_US (hl=en, gl=US).
 */
public final class NexTv_trailer_extractor {
    private static final String TAG = "NexTvTrailerExtractor";
    private static final String WATCH_URL = "https://www.youtube.com/watch?v=";
    private static final String REGION = "US";
    private static final String LANGUAGE = "en";
    private static final String WEB_UA =
            "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/133.0.0.0 Safari/537.36";
    private static final String VISION_UA =
            "Mozilla/5.0 (Macintosh; Intel Mac OS X 26_6) AppleWebKit/605.1.15 (KHTML, like Gecko) Version/26.0 Safari/605.1.15";
    private static final int CONNECT_TIMEOUT = 10000;
    private static final int READ_TIMEOUT = 15000;

    private static final class Client {
        final String name, version, userAgent;
        final boolean vision;
        Client(String name, String version, String userAgent, boolean vision) {
            this.name = name; this.version = version; this.userAgent = userAgent; this.vision = vision;
        }
    }

    private static final Client[] CLIENTS = new Client[] {
        new Client("WEB", "2.20260805.01.00", WEB_UA, false),
        new Client("VISIONOS", "1.04", VISION_UA, true)
    };

    private static final class Format {
        final String url, mime;
        final int height, bitrate;
        Format(String url, String mime, int height, int bitrate) {
            this.url=url; this.mime=mime; this.height=height; this.bitrate=bitrate;
        }
    }

    private NexTv_trailer_extractor() {}

    public static TrailerPlaybackSourceV2 extract(String videoId, int maxHeight,
                                                   boolean h264Only) throws Exception {
        if (videoId == null || !videoId.matches("[A-Za-z0-9_-]{11}")) {
            throw new IllegalArgumentException("Invalid YouTube video ID");
        }
        String watch = request(WATCH_URL + videoId + "&hl=" + LANGUAGE + "&gl=" + REGION, null, WEB_UA, null);
        String apiKey = match(watch, "\\\"INNERTUBE_API_KEY\\\"\\s*:\\s*\\\"([^\\\"]+)\\\"");
        String visitor = match(watch, "\\\"VISITOR_DATA\\\"\\s*:\\s*\\\"([^\\\"]+)\\\"");
        if (apiKey == null) throw new IllegalStateException("YouTube API key not found");

        List<Format> muxed = new ArrayList<>();
        List<Format> video = new ArrayList<>();
        List<Format> audio = new ArrayList<>();
        String hls = null;
        String lastStatus = "No player response";

        for (Client client : CLIENTS) {
            try {
                JSONObject body = playerBody(videoId, visitor, client);
                String endpoint = "https://www.youtube.com/youtubei/v1/player?key="
                        + apiKey + "&prettyPrint=false";
                String json = request(endpoint, body.toString(), client.userAgent,
                        client.vision ? "2" : null);
                JSONObject root = new JSONObject(json);
                JSONObject status = root.optJSONObject("playabilityStatus");
                String state = status == null ? "UNKNOWN" : status.optString("status", "UNKNOWN");
                if (!"OK".equals(state)) {
                    lastStatus = state + ": " + (status == null ? "" : status.optString("reason", ""));
                    Log.w(TAG, "client=" + client.name + " " + lastStatus);
                    continue;
                }
                JSONObject streaming = root.optJSONObject("streamingData");
                if (streaming == null) continue;
                collect(streaming.optJSONArray("formats"), true, maxHeight, h264Only, muxed, video, audio);
                collect(streaming.optJSONArray("adaptiveFormats"), false, maxHeight, h264Only, muxed, video, audio);
                if (hls == null) hls = streaming.optString("hlsManifestUrl", null);
                if (!muxed.isEmpty() || (!video.isEmpty() && !audio.isEmpty())) break;
            } catch (Exception e) {
                lastStatus = e.getClass().getSimpleName() + ": " + e.getMessage();
                Log.w(TAG, "client=" + client.name + " extraction failed: " + lastStatus);
            }
        }

        Format bestMuxed = choose(muxed, maxHeight);
        if (bestMuxed != null) {
            return new TrailerPlaybackSourceV2(bestMuxed.url, null, bestMuxed.mime,
                    null, bestMuxed.height, false);
        }
        // Prefer a single adaptive HLS source over manually merging two
        // independently downloaded tracks. Separate-track MergingMediaSource
        // repeatedly stalled in BUFFERING on Fire OS 8 during device tests.
        if (hls != null && !hls.isEmpty()) {
            return new TrailerPlaybackSourceV2(hls, null, "application/x-mpegURL",
                    null, 0, true);
        }
        Format bestVideo = choose(video, maxHeight);
        Format bestAudio = chooseAudio(audio);
        if (bestVideo != null && bestAudio != null) {
            return new TrailerPlaybackSourceV2(bestVideo.url, bestAudio.url,
                    bestVideo.mime, bestAudio.mime, bestVideo.height, false);
        }
        throw new IllegalStateException("No playable YouTube source (" + lastStatus + ")");
    }

    private static JSONObject playerBody(String videoId, String visitor, Client client)
            throws Exception {
        JSONObject c = new JSONObject()
                .put("clientName", client.name)
                .put("clientVersion", client.version)
                .put("hl", LANGUAGE).put("gl", REGION)
                .put("clientScreen", "WATCH");
        if (visitor != null && !visitor.isEmpty()) c.put("visitorData", visitor);
        if (client.vision) {
            c.put("deviceMake", "Apple").put("deviceModel", "RealityDevice17,1")
                    .put("osName", "visionOS").put("osVersion", "26.6.0.23O770")
                    .put("platform", "MOBILE");
        } else {
            c.put("platform", "DESKTOP");
        }
        JSONObject context = new JSONObject().put("client", c)
                .put("request", new JSONObject().put("useSsl", true));
        return new JSONObject().put("context", context)
                .put("videoId", videoId)
                .put("contentCheckOk", true)
                .put("racyCheckOk", true);
    }

    private static void collect(JSONArray formats, boolean progressive, int maxHeight,
                                boolean h264Only, List<Format> muxed,
                                List<Format> video, List<Format> audio) {
        if (formats == null) return;
        for (int i = 0; i < formats.length(); i++) {
            JSONObject f = formats.optJSONObject(i);
            if (f == null) continue;
            // Do not pass signatureCipher blobs to Media3. Only direct URLs are playable here.
            String url = f.optString("url", "");
            if (url.isEmpty()) continue;
            String mime = f.optString("mimeType", "");
            int height = f.optInt("height", 0);
            int bitrate = f.optInt("averageBitrate", f.optInt("bitrate", 0));
            String codecs = mime.toLowerCase();
            if (mime.startsWith("video/")) {
                if (h264Only && codecs.contains("codecs=")
                        && !codecs.contains("avc1")) continue;
                Format item = new Format(url, mime, height, bitrate);
                if (progressive) muxed.add(item); else video.add(item);
            } else if (mime.startsWith("audio/")
                    && (codecs.contains("audio/mp4") || codecs.contains("mp4a.40"))) {
                // Android 11 Fire OS 8 does not reliably decode the Opus/WebM
                // adaptive tracks returned by some YouTube clients. Keep AAC only.
                audio.add(new Format(url, mime, 0, bitrate));
            }
        }
    }

    private static Format choose(List<Format> formats, int maxHeight) {
        if (formats.isEmpty()) return null;
        Format best = null;
        long bestScore = Long.MIN_VALUE;
        for (Format candidate : formats) {
            // Prefer the highest resolution at or below the cap. Only if none
            // exists, choose the smallest resolution above the cap.
            long heightScore = candidate.height <= maxHeight
                    ? 100000L + candidate.height
                    : 10000L - candidate.height;
            long score = heightScore * 100000L + Math.min(candidate.bitrate, 99999);
            if (best == null || score > bestScore) {
                best = candidate;
                bestScore = score;
            }
        }
        return best;
    }

    private static Format chooseAudio(List<Format> formats) {
        if (formats.isEmpty()) return null;
        Collections.sort(formats, new Comparator<Format>() {
            @Override public int compare(Format a, Format b) {
                return Integer.compare(a.bitrate, b.bitrate);
            }
        });
        return formats.get(formats.size() - 1);
    }

    private static String request(String address, String payload, String userAgent,
                                  String apiFormatVersion) throws Exception {
        HttpURLConnection c = (HttpURLConnection) new URL(address).openConnection();
        c.setConnectTimeout(CONNECT_TIMEOUT);
        c.setReadTimeout(READ_TIMEOUT);
        c.setInstanceFollowRedirects(true);
        c.setRequestProperty("User-Agent", userAgent);
        c.setRequestProperty("Accept-Language", "en-US,en;q=0.9");
        c.setRequestProperty("Origin", "https://www.youtube.com");
        c.setRequestProperty("Referer", "https://www.youtube.com/");
        if (apiFormatVersion != null) c.setRequestProperty("X-Goog-Api-Format-Version", apiFormatVersion);
        if (payload != null) {
            c.setRequestMethod("POST");
            c.setDoOutput(true);
            c.setRequestProperty("Content-Type", "application/json");
            byte[] data = payload.getBytes(StandardCharsets.UTF_8);
            try (OutputStream out = c.getOutputStream()) { out.write(data); }
        }
        int code = c.getResponseCode();
        InputStream in = code >= 200 && code < 300 ? c.getInputStream() : c.getErrorStream();
        if (in == null) throw new IllegalStateException("YouTube HTTP " + code);
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        byte[] buffer = new byte[8192];
        int n;
        try (InputStream src = in) {
            while ((n = src.read(buffer)) != -1) out.write(buffer, 0, n);
        } finally {
            c.disconnect();
        }
        if (code < 200 || code >= 300) throw new IllegalStateException("YouTube HTTP " + code);
        return out.toString("UTF-8");
    }

    private static String match(String text, String regex) {
        if (text == null) return null;
        Matcher m = Pattern.compile(regex).matcher(text);
        return m.find() ? m.group(1) : null;
    }
}
