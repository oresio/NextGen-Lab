package app.nextv.trailer;

import org.json.JSONArray;
import org.json.JSONObject;
import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.Map;

/** Minimal InnerTube extractor for the NexTv banner. Call only from a worker thread. */
public final class YouTubeTrailerExtractor {
    private static final String UA = "com.google.android.youtube/20.10.35 (Linux; U; Android 14; en_US) gzip";
    private static final String WATCH_UA = "Mozilla/5.0 (Linux; Android 12; Android TV) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/133.0.0.0 Safari/537.36";
    private static final long CACHE_MS = 3 * 60 * 60 * 1000L;
    private static final Map<String, CacheEntry> CACHE = new LinkedHashMap<String, CacheEntry>(32, .75f, true) {
        @Override protected boolean removeEldestEntry(Map.Entry<String, CacheEntry> eldest) { return size() > 64; }
    };
    private static final class CacheEntry {
        final String url; final long at;
        CacheEntry(String u) { url=u; at=System.currentTimeMillis(); }
    }

    private YouTubeTrailerExtractor() {}

    public static String extract(String videoId) throws Exception {
        if (videoId == null || !videoId.matches("[A-Za-z0-9_-]{11}")) return null;
        synchronized (CACHE) {
            CacheEntry e=CACHE.get(videoId);
            if (e!=null && System.currentTimeMillis()-e.at<CACHE_MS) return e.url;
        }
        String watch = request("https://www.youtube.com/watch?v="+videoId+"&hl=en", null, null);
        String apiKey = match(watch, "\\\"INNERTUBE_API_KEY\\\"\\s*:\\s*\\\"([^\\\"]+)\\\"");
        String visitor = match(watch, "\\\"VISITOR_DATA\\\"\\s*:\\s*\\\"([^\\\"]+)\\\"");
        if (apiKey == null) apiKey = match(watch, "INNERTUBE_API_KEY\\s*[:=]\\s*\\\"([^\\\"]+)\\\"");
        if (apiKey == null) throw new IllegalStateException("YouTube API key not found in watch page");

        JSONObject client = new JSONObject();
        client.put("clientName", "ANDROID");
        client.put("clientVersion", "20.10.35");
        client.put("androidSdkVersion", 34);
        client.put("osName", "Android");
        client.put("osVersion", "14");
        client.put("hl", "en");
        client.put("platform", "MOBILE");
        client.put("gl", "US");
        if (visitor != null) client.put("visitorData", visitor);
        JSONObject context = new JSONObject().put("client", client);
        JSONObject playback = new JSONObject().put("contentPlaybackContext",
                new JSONObject().put("html5Preference", "HTML5_PREF_WANTS"));
        JSONObject body = new JSONObject().put("videoId", videoId)
                .put("contentCheckOk", true).put("racyCheckOk", true)
                .put("context", context).put("playbackContext", playback);
        String endpoint = "https://www.youtube.com/youtubei/v1/player?key="+apiKey+"&prettyPrint=false";
        String response = request(endpoint, body.toString(), visitor);
        JSONObject root = new JSONObject(response);
        JSONObject status = root.optJSONObject("playabilityStatus");
        if (status != null && !"OK".equals(status.optString("status"))) {
            throw new IllegalStateException("YouTube playback status: "+status.optString("status"));
        }
        JSONObject streaming = root.optJSONObject("streamingData");
        if (streaming == null) throw new IllegalStateException("YouTube returned no streamingData");
        String best = choose(streaming.optJSONArray("formats"));
        if (best == null) best = streaming.optString("hlsManifestUrl", null);
        if (best == null || best.isEmpty()) throw new IllegalStateException("No direct playable trailer stream");
        synchronized (CACHE) { CACHE.put(videoId, new CacheEntry(best)); }
        return best;
    }

    private static String choose(JSONArray formats) {
        if (formats == null) return null;
        String best=null; int bestScore=-1;
        for (int i=0;i<formats.length();i++) {
            JSONObject f=formats.optJSONObject(i); if (f==null) continue;
            String url=f.optString("url", null);
            String mime=f.optString("mimeType", "");
            if (url==null || url.isEmpty() || !mime.startsWith("video/")) continue;
            int h=f.optInt("height", 0), bitrate=f.optInt("bitrate", 0);
            int score=(h<=720?h:720-(h-720))*100000+Math.min(bitrate,99999);
            if (score>bestScore) { bestScore=score; best=url; }
        }
        return best;
    }

    private static String request(String address, String payload, String visitor) throws Exception {
        HttpURLConnection c=(HttpURLConnection)new URL(address).openConnection();
        c.setConnectTimeout(12000); c.setReadTimeout(18000); c.setInstanceFollowRedirects(true);
        c.setRequestProperty("User-Agent", payload == null ? WATCH_UA : UA);
        c.setRequestProperty("Accept-Language", "en-US,en;q=0.9");
        c.setRequestProperty("Origin", "https://www.youtube.com");
        if (visitor!=null) c.setRequestProperty("X-Goog-Visitor-Id", visitor);
        if (payload!=null) {
            c.setRequestMethod("POST"); c.setDoOutput(true);
            c.setRequestProperty("Content-Type", "application/json");
            c.setRequestProperty("X-YouTube-Client-Name", "3");
            c.setRequestProperty("X-YouTube-Client-Version", "20.10.35");
            byte[] data=payload.getBytes(StandardCharsets.UTF_8);
            try (OutputStream out=c.getOutputStream()) { out.write(data); }
        }
        int code=c.getResponseCode();
        InputStream in=code>=200 && code<300 ? c.getInputStream() : c.getErrorStream();
        if (in==null) throw new IllegalStateException("YouTube HTTP "+code);
        ByteArrayOutputStream out=new ByteArrayOutputStream();
        byte[] buffer=new byte[8192]; int n;
        try (InputStream src=in) { while((n=src.read(buffer))!=-1) out.write(buffer,0,n); }
        c.disconnect();
        if (code<200 || code>=300) throw new IllegalStateException("YouTube HTTP "+code);
        return out.toString("UTF-8");
    }

    private static String match(String text, String regex) {
        if (text==null) return null;
        java.util.regex.Matcher m=java.util.regex.Pattern.compile(regex).matcher(text);
        return m.find()?m.group(1):null;
    }
}
