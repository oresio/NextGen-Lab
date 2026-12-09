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
        final int height, bitrate, itag, fps;
        final String origin, client;
        Format(String url, String mime, int height, int bitrate, int itag, int fps,
               String origin, String client) {
            this.url=url; this.mime=mime; this.height=height; this.bitrate=bitrate;
            this.itag=itag; this.fps=fps; this.origin=origin; this.client=client;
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
                collect(streaming.optJSONArray("formats"), true, maxHeight, h264Only, client.name, muxed, video, audio);
                collect(streaming.optJSONArray("adaptiveFormats"), false, maxHeight, h264Only, client.name, muxed, video, audio);
                // Keep candidates from both compatible clients. The first client
                // can expose a low-bitrate muxed stream while the next exposes
                // a better H.264 track within the same 720p ceiling.
            } catch (Exception e) {
                lastStatus = e.getClass().getSimpleName() + ": " + e.getMessage();
                Log.w(TAG, "client=" + client.name + " extraction failed: " + lastStatus);
            }
        }

        Format bestMuxed = choose(muxed, maxHeight);
        Format bestVideo = chooseAdaptiveVideo(video, maxHeight);
        Format bestAudio = chooseAudio(audio);

        // Stability experiment: prefer one progressive MP4 containing both
        // audio and video. This avoids two simultaneous CDN transfers and
        // MergingMediaSource synchronization during playback. Separate tracks
        // remain a fallback only when YouTube exposes no compatible muxed MP4.
        boolean useMuxed = bestMuxed != null;
        if (!useMuxed && bestVideo != null && bestAudio != null) {
            Log.i(TAG, "muxed MP4 unavailable; falling back to separate MP4 video + AAC audio");
        }

        if (useMuxed) {
            logSelected(bestMuxed, "MUXED");
            return new TrailerPlaybackSourceV2(bestMuxed.url, null, bestMuxed.mime,
                    null, bestMuxed.height, false, bestMuxed.itag, bestMuxed.fps,
                    bestMuxed.origin, bestMuxed.client);
        }
        // Do not return HLS: the retained base APK has an incompatible HLS runtime.
        if (bestVideo != null && bestAudio != null) {
            logSelected(bestVideo, "ADAPTIVE_VIDEO");
            Log.i(TAG, "SELECTED_AUDIO bitrate=" + bestAudio.bitrate + " mime=" + bestAudio.mime
                    + " itag=" + bestAudio.itag + " origin=" + bestAudio.origin
                    + " client=" + bestAudio.client);
            return new TrailerPlaybackSourceV2(bestVideo.url, bestAudio.url,
                    bestVideo.mime, bestAudio.mime, bestVideo.height, false,
                    bestVideo.itag, bestVideo.fps, bestVideo.origin, bestVideo.client);
        }
        Log.w(TAG, "no compatible MP4/H264 + MP4/AAC tracks; muxed=" + muxed.size()
                + " video=" + video.size() + " audio=" + audio.size());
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
                                boolean h264Only, String client, List<Format> muxed,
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
            int itag = f.optInt("itag", -1);
            int fps = f.optInt("fps", 0);
            String origin = progressive ? "formats" : "adaptiveFormats";
            String codecs = mime.toLowerCase(java.util.Locale.ROOT);
            if (codecs.startsWith("video/mp4")) {
                // The Fire OS 8 path is deliberately restricted to progressive
                // MP4/H.264. Reject unknown codecs instead of silently passing
                // VP9/AV1/WebM or a format without an explicit codec declaration.
                if (h264Only && !codecs.contains("avc1")) {
                    Log.d(TAG, "reject video format: not explicit H.264 mime=" + mime);
                    continue;
                }
                Format item = new Format(url, mime, height, bitrate, itag, fps, origin, client);
                if (progressive) muxed.add(item); else video.add(item);
            } else if (codecs.startsWith("audio/mp4") && codecs.contains("mp4a.40")) {
                // Fire OS 8: accept AAC in MP4 only; reject Opus/WebM and
                // audio formats whose codec is not explicitly identified.
                audio.add(new Format(url, mime, 0, bitrate, f.optInt("itag", -1),
                        f.optInt("fps", 0), origin, client));
            } else if (codecs.startsWith("video/") || codecs.startsWith("audio/")) {
                Log.d(TAG, "reject unsupported format mime=" + mime);
            }
        }
    }

    private static void logSelected(Format f, String kind) {
        boolean hasN = hasQueryParameter(f.url, "n");
        Log.i(TAG, "SELECTED_STREAM kind=" + kind + " itag=" + f.itag
                + " resolution=" + f.height + "p fps=" + f.fps
                + " mime=" + f.mime + " bitrate=" + f.bitrate
                + " origin=" + f.origin + " client=" + f.client
                + " urlHasN=" + hasN + " urlHasRatebypass=" + hasQueryParameter(f.url, "ratebypass"));
    }

    private static boolean hasQueryParameter(String address, String key) {
        try {
            String query = new URL(address).getQuery();
            if (query == null) return false;
            for (String part : query.split("&")) {
                int equals = part.indexOf('=');
                String name = equals >= 0 ? part.substring(0, equals) : part;
                if (key.equals(name)) return true;
            }
        } catch (Exception ignored) {}
        return false;
    }

    private static Format choose(List<Format> formats, int maxHeight) {
        if (formats.isEmpty()) return null;
        Format best = null;
        for (Format candidate : formats) {
            // Enforce the 720p ceiling strictly. Compare the full bitrate:
            // clamping at 99,999 made HD candidates indistinguishable.
            if (candidate.height <= 0 || candidate.height > maxHeight) continue;
            // Keep the diagnostic stream on the conservative <=30fps path
            // for Fire OS 8 hardware decoding; unknown FPS remains observable.
            if (candidate.fps > 30) {
                Log.d(TAG, "reject video format: fps exceeds 30 itag=" + candidate.itag
                        + " fps=" + candidate.fps + " height=" + candidate.height);
                continue;
            }
            if (best == null || candidate.height > best.height
                    || (candidate.height == best.height && candidate.bitrate > best.bitrate)) {
                best = candidate;
            }
        }
        return best;
    }

    /**
     * Adaptive video is downloaded independently from AAC on this device.
     * The diagnostic run showed the 720p track starving after ~13 seconds
     * (only 94ms remained buffered). Prefer a <=480p H.264 track at or below
     * 900kbps; if YouTube offers no candidate under that bitrate, choose the
     * lowest-bitrate <=480p candidate. Fall back to the previous selector only
     * when no lower-resolution adaptive track exists.
     */
    private static Format chooseAdaptiveVideo(List<Format> formats, int maxHeight) {
        if (formats.isEmpty()) return null;
        final int safeHeight = Math.min(maxHeight, 480);
        final int safeBitrate = 900000;
        Format bestSafe = null;
        Format lowestWithinHeight = null;
        for (Format candidate : formats) {
            if (candidate.height <= 0 || candidate.height > safeHeight) continue;
            if (candidate.fps > 30) continue;
            if (lowestWithinHeight == null || candidate.bitrate < lowestWithinHeight.bitrate
                    || (candidate.bitrate == lowestWithinHeight.bitrate
                    && candidate.height > lowestWithinHeight.height)) {
                lowestWithinHeight = candidate;
            }
            if (candidate.bitrate > safeBitrate) continue;
            if (bestSafe == null || candidate.height > bestSafe.height
                    || (candidate.height == bestSafe.height && candidate.bitrate > bestSafe.bitrate)) {
                bestSafe = candidate;
            }
        }
        Format selected = bestSafe != null ? bestSafe : lowestWithinHeight;
        if (selected == null) {
            Log.w(TAG, "no adaptive video at or below 480p; retaining legacy selector");
            return choose(formats, maxHeight);
        }
        Log.i(TAG, "ADAPTIVE_BANDWIDTH_POLICY selectedItag=" + selected.itag
                + " height=" + selected.height + " fps=" + selected.fps
                + " bitrate=" + selected.bitrate + " safeCeiling=" + safeBitrate);
        return selected;
    }

    private static Format chooseAudio(List<Format> formats) {
        if (formats.isEmpty()) return null;
        Format best = null;
        for (Format candidate : formats) {
            if (best == null || candidate.bitrate > best.bitrate) best = candidate;
        }
        return best;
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
