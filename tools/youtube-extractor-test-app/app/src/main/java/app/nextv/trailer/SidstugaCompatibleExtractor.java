package app.nextv.trailer;

import android.util.Log;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URI;
import java.net.URL;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * NexTv-side port of the Sidstuga extractor strategy.
 *
 * Uses multiple InnerTube client profiles, ranks progressive and adaptive
 * streams, supports separate audio/video URLs and HLS master manifests.
 * All network calls must be made from a worker thread.
 */
public final class SidstugaCompatibleExtractor {
    private static final String TAG = "NexTvTrailerExtract";
    private static final String WATCH_UA =
            "Mozilla/5.0 (Linux; Android 12; Android TV) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/133.0.0.0 Safari/537.36";
    private static final long CACHE_TTL_MS = 3L * 60L * 60L * 1000L;
    private static final int CACHE_LIMIT = 64;
    private static final int CONNECT_TIMEOUT_MS = 10000;
    private static final int READ_TIMEOUT_MS = 15000;
    private static final Pattern API_KEY = Pattern.compile("\\\"INNERTUBE_API_KEY\\\"\\s*:\\s*\\\"([^\\\"]+)\\\"");
    private static final Pattern VISITOR = Pattern.compile("\\\"VISITOR_DATA\\\"\\s*:\\s*\\\"([^\\\"]+)\\\"");
    private static final Map<String, CacheEntry> CACHE =
            new LinkedHashMap<String, CacheEntry>(32, 0.75f, true) {
                @Override protected boolean removeEldestEntry(Map.Entry<String, CacheEntry> e) {
                    return size() > CACHE_LIMIT;
                }
            };

    /*
     * Keep extraction independent from the Android version/device.
     * WEB is the primary InnerTube profile; VISIONOS is a fallback profile.
     * Do not spoof Android/iOS app clients: current NewPipe removed those
     * request profiles because their PoToken flow is no longer available.
     */
    private static final Client[] CLIENTS = new Client[] {
        new Client("web", "1", "2.20260805.01.00",
            "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/133.0.0.0 Safari/537.36",
            "WEB", null, null, "Windows", "10.0", 0, 0),
        new Client("visionos", "101", "1.04",
            "Mozilla/5.0 (Macintosh; Intel Mac OS X 26_6) AppleWebKit/605.1.15 (KHTML, like Gecko) Version/26.0 Safari/605.1.15",
            "VISIONOS", "Apple", "RealityDevice17,1", "visionOS", "26.6.0.23O770", 0, 1)
    };

    private static final class Client {
        final String key, id, version, userAgent, clientName, make, model, osName, osVersion;
        final int sdk, priority;
        Client(String key, String id, String version, String userAgent,
               String clientName, String make, String model, String osName,
               String osVersion, int sdk, int priority) {
            this.key=key; this.id=id; this.version=version; this.userAgent=userAgent;
            this.clientName=clientName; this.make=make; this.model=model;
            this.osName=osName; this.osVersion=osVersion; this.sdk=sdk; this.priority=priority;
        }
    }

    private static final class CacheEntry {
        final TrailerPlaybackSourceV2 source;
        final long createdAt;
        CacheEntry(TrailerPlaybackSourceV2 source) {
            this.source=source; this.createdAt=System.currentTimeMillis();
        }
    }

    private static final class Candidate {
        final String url, mime, codecs, client;
        final int height, fps, priority;
        final long bitrate;
        final boolean audio, video, muxed, hasN;
        Candidate(String url, String mime, String codecs, String client,
                  int height, int fps, long bitrate, int priority,
                  boolean audio, boolean video, boolean muxed, boolean hasN) {
            this.url=url; this.mime=mime; this.codecs=codecs; this.client=client;
            this.height=height; this.fps=fps; this.bitrate=bitrate; this.priority=priority;
            this.audio=audio; this.video=video; this.muxed=muxed; this.hasN=hasN;
        }
    }

    private SidstugaCompatibleExtractor() {}

    public static TrailerPlaybackSourceV2 extract(String videoId, int maxHeight,
                                                   boolean h264Only) throws Exception {
        if (videoId == null || !videoId.matches("[A-Za-z0-9_-]{11}")) {
            throw new IllegalArgumentException("Invalid YouTube video ID");
        }
        int target = maxHeight <= 0 ? 1080 : maxHeight;
        String cacheKey = videoId + "|" + target + "|" + h264Only;
        synchronized (CACHE) {
            CacheEntry e=CACHE.get(cacheKey);
            if (e != null && System.currentTimeMillis()-e.createdAt < CACHE_TTL_MS) {
                return e.source;
            }
        }

        long deadline = System.currentTimeMillis() + 30000L;
        String watch = request("https://www.youtube.com/watch?v=" + videoId + "&hl=en",
                null, null, null, WATCH_UA);
        String apiKey = match(API_KEY, watch);
        String visitor = match(VISITOR, watch);
        if (apiKey == null) throw new IllegalStateException("YouTube API key missing");
        // A watch-page visitor value is not always accepted by player requests.

        List<Candidate> videos = new ArrayList<>();
        List<Candidate> audios = new ArrayList<>();
        List<Candidate> muxed = new ArrayList<>();
        List<String> hls = new ArrayList<>();
        Map<String, String> hlsClients = new LinkedHashMap<>();

        for (Client client : CLIENTS) {
            if (System.currentTimeMillis() >= deadline) break;
            try {
                String clientVisitor = fetchVisitorData(visitor, client);
                JSONObject response = fetchPlayerResponse(apiKey, videoId, clientVisitor, client);
                JSONObject status = response.optJSONObject("playabilityStatus");
                String playStatus = status == null ? "UNKNOWN" : status.optString("status", "UNKNOWN");
                if (!"OK".equals(playStatus)) {
                    String reason = status == null ? "" : status.optString("reason", "");
                    JSONArray messages = status == null ? null : status.optJSONArray("messages");
                    Log.d(TAG, "client=" + client.key + " playability=" + playStatus
                            + " reason=" + reason + " messages=" + String.valueOf(messages));
                    continue;
                }
                JSONObject streaming = response.optJSONObject("streamingData");
                if (streaming == null) continue;
                collect(streaming.optJSONArray("formats"), client, target, h264Only,
                        videos, audios, muxed, true);
                collect(streaming.optJSONArray("adaptiveFormats"), client, target, h264Only,
                        videos, audios, muxed, false);
                String manifest = streaming.optString("hlsManifestUrl", "");
                if (!manifest.isEmpty()) {
                    hls.add(manifest);
                    hlsClients.put(manifest, client.key);
                }
            } catch (Exception ex) {
                Log.w(TAG, "client=" + client.key + " failed: " + ex.getMessage());
            }
        }

        // Match Sidstuga's CDN probe: GET Range bytes=0-0, accept only 200/206,
        // and fall back through ranked candidates instead of trusting the first URL.
        Candidate bestMuxed = bestReachable(muxed, target, h264Only, false, deadline);
        Candidate bestVideo = bestReachable(videos, target, h264Only, true, deadline);
        Candidate bestAudio = bestReachableAudio(audios,
                bestVideo == null ? null : bestVideo.client, deadline);

        TrailerPlaybackSourceV2 result = null;
        if (bestVideo != null && bestAudio != null
                && bestVideo.client.equals(bestAudio.client)) {
            result = new TrailerPlaybackSourceV2(bestVideo.url, bestAudio.url,
                    bestVideo.mime, bestAudio.mime, bestVideo.height, false);
        } else if (bestMuxed != null) {
            result = new TrailerPlaybackSourceV2(bestMuxed.url, null,
                    bestMuxed.mime, null, bestMuxed.height, false);
        } else if (bestVideo != null && bestAudio != null) {
            result = new TrailerPlaybackSourceV2(bestVideo.url, bestAudio.url,
                    bestVideo.mime, bestAudio.mime, bestVideo.height, false);
        }

        if (result == null) {
            for (String manifest : hls) {
                if (System.currentTimeMillis() >= deadline) break;
                try {
                    HlsVariant variant = chooseHlsVariant(manifest, target);
                    if (variant != null) {
                        result = new TrailerPlaybackSourceV2(variant.url, null,
                                "application/x-mpegURL", null, variant.height, true);
                        break;
                    }
                    result = new TrailerPlaybackSourceV2(manifest, null,
                            "application/x-mpegURL", null, 0, true);
                    break;
                } catch (Exception ex) {
                    Log.w(TAG, "HLS candidate failed: " + ex.getMessage());
                }
            }
        }

        if (result == null) throw new IllegalStateException("No playable YouTube source");
        synchronized (CACHE) { CACHE.put(cacheKey, new CacheEntry(result)); }
        Log.i(TAG, "resolved " + videoId + " height=" + result.height
                + " separateAudio=" + result.hasSeparateAudio() + " hls=" + result.hls);
        return result;
    }

    private static JSONObject fetchPlayerResponse(String apiKey, String videoId,
                                                    String visitor, Client client) throws Exception {
        JSONObject body = buildContext(client, visitor)
                .put("videoId", videoId)
                .put("contentCheckOk", true).put("racyCheckOk", true)
                .put("playbackContext", new JSONObject().put("contentPlaybackContext",
                        new JSONObject().put("html5Preference", "HTML5_PREF_WANTS")));
        String endpoint = "https://youtubei.googleapis.com/youtubei/v1/player?prettyPrint=false&t="
                + randomCpn() + "&id=" + videoId;
        String response = request(endpoint, body.toString(), visitor, client, client.userAgent);
        return new JSONObject(response);
    }

    private static JSONObject buildContext(Client client, String visitor) throws Exception {
        JSONObject c = new JSONObject();
        c.put("clientName", client.clientName);
        c.put("clientVersion", client.version);
        c.put("clientScreen", "WATCH");
        c.put("hl", "en");
        if (visitor != null && !visitor.isEmpty()) c.put("visitorData", visitor);
        if (client.make != null) c.put("deviceMake", client.make);
        if (client.model != null) c.put("deviceModel", client.model);
        if (client.osName != null) c.put("osName", client.osName);
        if (client.osVersion != null) c.put("osVersion", client.osVersion);
        if (client.sdk > 0) c.put("androidSdkVersion", client.sdk);
        c.put("platform", client.key.equals("visionos") ? "MOBILE" : "DESKTOP");
        JSONObject context = new JSONObject().put("client", c)
                .put("request", new JSONObject().put("useSsl", true)
                        .put("internalExperimentFlags", new JSONArray()))
                .put("user", new JSONObject().put("lockedSafetyMode", false));
        return new JSONObject().put("context", context);
    }

    private static String fetchVisitorData(String fallback, Client client) throws Exception {
        JSONObject body = buildContext(client, null);
        String endpoint = "https://youtubei.googleapis.com/youtubei/v1/visitor_id?prettyPrint=false";
        String response = request(endpoint, body.toString(), null, client, client.userAgent);
        JSONObject root = new JSONObject(response);
        JSONObject responseContext = root.optJSONObject("responseContext");
        String visitor = responseContext == null ? null
                : responseContext.optString("visitorData", null);
        return visitor == null || visitor.isEmpty() ? fallback : visitor;
    }

    private static String randomCpn() {
        final String alphabet = "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789-_";
        java.security.SecureRandom random = new java.security.SecureRandom();
        StringBuilder out = new StringBuilder(12);
        for (int i = 0; i < 12; i++) out.append(alphabet.charAt(random.nextInt(alphabet.length())));
        return out.toString();
    }

    private static void collect(JSONArray formats, Client client, int maxHeight,
                                boolean h264Only, List<Candidate> videos,
                                List<Candidate> audios, List<Candidate> muxed,
                                boolean progressive) {
        if (formats == null) return;
        for (int i=0; i<formats.length(); i++) {
            JSONObject f = formats.optJSONObject(i);
            if (f == null) continue;
            String url = f.optString("url", "");
            if (url.isEmpty()) {
                // The original Sidstuga selection path also consumes resolved
                // "url" values here; never pass a cipher blob to Media3.
                continue;
            }
            String mime = f.optString("mimeType", "");
            String codecs = codecString(mime);
            int height = f.optInt("height", qualityHeight(f.optString("qualityLabel", "")));
            int fps = f.optInt("fps", 0);
            long bitrate = f.optLong("averageBitrate", f.optLong("bitrate", 0));
            boolean video = mime.startsWith("video/");
            boolean audio = mime.startsWith("audio/");
            if (!video && !audio) continue;
            if (video && h264Only && codecs != null
                    && !codecs.toLowerCase().contains("avc1")) continue;
            Candidate candidate = new Candidate(url, mime, codecs, client.key,
                    height, fps, bitrate, client.priority, audio, video, progressive && video, url.contains("n="));
            if (audio) audios.add(candidate);
            if (video) {
                if (progressive) muxed.add(candidate);
                else videos.add(candidate);
            }
        }
    }

    private static Candidate bestReachable(List<Candidate> candidates, int target,
                                             boolean h264Only, boolean videoOnly,
                                             long deadline) {
        List<Candidate> ranked = new ArrayList<>();
        for (Candidate c : candidates) {
            if (videoOnly && !c.video) continue;
            if (h264Only && c.codecs != null
                    && !c.codecs.toLowerCase().contains("avc1")) continue;
            ranked.add(c);
        }
        Collections.sort(ranked, new Comparator<Candidate>() {
            @Override public int compare(Candidate a, Candidate b) {
                int ca = heightClass(a.height, target), cb = heightClass(b.height, target);
                if (ca != cb) return Integer.compare(ca, cb);
                int h = Integer.compare(Math.min(a.height, target), Math.min(b.height, target));
                if (h != 0) return h;
                int fps = Integer.compare(a.fps, b.fps);
                if (fps != 0) return fps;
                int bitrate = Long.compare(a.bitrate, b.bitrate);
                if (bitrate != 0) return bitrate;
                if (a.hasN != b.hasN) return a.hasN ? -1 : 1;
                return Integer.compare(b.priority, a.priority);
            }
        });
        for (int i = ranked.size() - 1; i >= 0 && System.currentTimeMillis() < deadline; i--) {
            Candidate candidate = ranked.get(i);
            boolean reachable = probeCandidate(candidate);
            Log.d(TAG, "CDN probe type=" + (candidate.audio ? "audio" : "video")
                    + " client=" + candidate.client + " height=" + candidate.height
                    + " reachable=" + reachable);
            if (reachable) return candidate;
        }
        return null;
    }

    private static Candidate bestReachableAudio(List<Candidate> candidates,
                                                  String preferredClient, long deadline) {
        List<Candidate> ranked = new ArrayList<>();
        for (Candidate c : candidates) {
            if (preferredClient == null || preferredClient.equals(c.client)) ranked.add(c);
        }
        if (ranked.isEmpty()) ranked.addAll(candidates);
        Collections.sort(ranked, new Comparator<Candidate>() {
            @Override public int compare(Candidate a, Candidate b) {
                int codec = Integer.compare(audioCodecRank(a.codecs), audioCodecRank(b.codecs));
                if (codec != 0) return codec;
                int bitrate = Long.compare(a.bitrate, b.bitrate);
                if (bitrate != 0) return bitrate;
                if (a.hasN != b.hasN) return a.hasN ? -1 : 1;
                return Integer.compare(b.priority, a.priority);
            }
        });
        for (int i = ranked.size() - 1; i >= 0 && System.currentTimeMillis() < deadline; i--) {
            Candidate candidate = ranked.get(i);
            boolean reachable = probeCandidate(candidate);
            Log.d(TAG, "CDN probe type=audio client=" + candidate.client
                    + " reachable=" + reachable);
            if (reachable) return candidate;
        }
        return null;
    }

    /** Sidstuga sondarCandidato(): small ranged GET, accepting HTTP 200 or 206. */
    private static boolean probeCandidate(Candidate candidate) {
        HttpURLConnection connection = null;
        try {
            connection = (HttpURLConnection) new URL(candidate.url).openConnection();
            connection.setConnectTimeout(2000);
            connection.setReadTimeout(2000);
            connection.setInstanceFollowRedirects(true);
            connection.setRequestMethod("GET");
            connection.setRequestProperty("Range", "bytes=0-0");
            connection.setRequestProperty("Accept-Encoding", "identity");
            connection.setRequestProperty("User-Agent", userAgent(candidate.client));
            connection.setRequestProperty("Referer", "https://www.youtube.com/");
            int status = connection.getResponseCode();
            if (status != HttpURLConnection.HTTP_OK && status != HttpURLConnection.HTTP_PARTIAL) {
                return false;
            }
            InputStream stream = connection.getInputStream();
            if (stream == null) return false;
            try { stream.read(); } finally { stream.close(); }
            return true;
        } catch (Exception error) {
            return false;
        } finally {
            if (connection != null) connection.disconnect();
        }
    }

    private static String userAgent(String clientKey) {
        for (Client client : CLIENTS) {
            if (client.key.equals(clientKey)) return client.userAgent;
        }
        return WATCH_UA;
    }

    private static Candidate best(List<Candidate> candidates, int target,
                                  boolean h264Only, boolean videoOnly) {
        if (candidates.isEmpty()) return null;
        List<Candidate> usable = new ArrayList<>();
        for (Candidate c : candidates) {
            if (videoOnly && !c.video) continue;
            if (h264Only && c.codecs != null
                    && !c.codecs.toLowerCase().contains("avc1")) continue;
            usable.add(c);
        }
        if (usable.isEmpty()) return null;
        Collections.sort(usable, new Comparator<Candidate>() {
            @Override public int compare(Candidate a, Candidate b) {
                int ca = heightClass(a.height, target), cb = heightClass(b.height, target);
                if (ca != cb) return Integer.compare(ca, cb);
                int h = Integer.compare(Math.min(a.height, target), Math.min(b.height, target));
                if (h != 0) return h;
                int fps = Integer.compare(a.fps, b.fps);
                if (fps != 0) return fps;
                int bitrate = Long.compare(a.bitrate, b.bitrate);
                if (bitrate != 0) return bitrate;
                if (a.hasN != b.hasN) return a.hasN ? -1 : 1;
                return Integer.compare(b.priority, a.priority);
            }
        });
        return usable.get(usable.size()-1);
    }

    private static Candidate bestAudio(List<Candidate> candidates, String preferredClient) {
        if (candidates.isEmpty()) return null;
        if (preferredClient != null) {
            List<Candidate> preferred = new ArrayList<>();
            for (Candidate candidate : candidates) {
                if (preferredClient.equals(candidate.client)) preferred.add(candidate);
            }
            if (!preferred.isEmpty()) candidates = preferred;
        }
        Collections.sort(candidates, new Comparator<Candidate>() {
            @Override public int compare(Candidate a, Candidate b) {
                int codec = Integer.compare(audioCodecRank(a.codecs), audioCodecRank(b.codecs));
                if (codec != 0) return codec;
                int bitrate = Long.compare(a.bitrate, b.bitrate);
                if (bitrate != 0) return bitrate;
                if (a.hasN != b.hasN) return a.hasN ? -1 : 1;
                return Integer.compare(b.priority, a.priority);
            }
        });
        return candidates.get(candidates.size()-1);
    }

    private static int heightClass(int height, int target) {
        if (height <= 0) return 0;
        return height <= target ? 2 : 1;
    }

    private static int audioCodecRank(String codecs) {
        if (codecs == null) return 0;
        String s=codecs.toLowerCase();
        if (s.contains("mp4a")) return 3;
        if (s.contains("opus")) return 2;
        if (s.contains("vorbis")) return 1;
        return 0;
    }

    private static String codecString(String mime) {
        if (mime == null) return null;
        int i=mime.indexOf("codecs=");
        if (i < 0) return null;
        String s=mime.substring(i+7).trim();
        if (s.startsWith("\"")) s=s.substring(1);
        if (s.endsWith("\"")) s=s.substring(0,s.length()-1);
        return s;
    }

    private static int qualityHeight(String label) {
        Matcher m=Pattern.compile("(\\d{2,4})p").matcher(label == null ? "" : label);
        return m.find() ? Integer.parseInt(m.group(1)) : 0;
    }

    private static final class HlsVariant {
        final String url; final int height; final long bandwidth;
        HlsVariant(String url, int height, long bandwidth) {
            this.url=url; this.height=height; this.bandwidth=bandwidth;
        }
    }

    private static HlsVariant chooseHlsVariant(String manifestUrl, int target) throws Exception {
        String text = request(manifestUrl, null, null, null, WATCH_UA);
        if (text == null || !text.contains("#EXTM3U")) return null;
        if (!text.contains("#EXT-X-STREAM-INF")) {
            return new HlsVariant(manifestUrl, 0, 0);
        }
        String[] lines=text.split("\\r?\\n");
        List<HlsVariant> variants=new ArrayList<>();
        long bandwidth=0; int height=0;
        for (int i=0;i<lines.length;i++) {
            String line=lines[i].trim();
            if (line.startsWith("#EXT-X-STREAM-INF:")) {
                bandwidth=numberAttr(line,"BANDWIDTH",0);
                String resolution=attr(line,"RESOLUTION");
                if (resolution != null && resolution.contains("x")) {
                    try { height=Integer.parseInt(resolution.substring(resolution.indexOf('x')+1)); }
                    catch (Exception ignored) { height=0; }
                } else height=0;
                for (int j=i+1;j<lines.length;j++) {
                    String candidate=lines[j].trim();
                    if (candidate.length()==0 || candidate.startsWith("#")) continue;
                    variants.add(new HlsVariant(new URL(new URL(manifestUrl), candidate).toString(), height, bandwidth));
                    i=j;
                    break;
                }
            }
        }
        if (variants.isEmpty()) return new HlsVariant(manifestUrl, 0, 0);
        Collections.sort(variants, new Comparator<HlsVariant>() {
            @Override public int compare(HlsVariant a, HlsVariant b) {
                int ca=heightClass(a.height,target), cb=heightClass(b.height,target);
                if (ca!=cb) return Integer.compare(ca,cb);
                int h=Integer.compare(Math.min(a.height,target),Math.min(b.height,target));
                if (h!=0) return h;
                return Long.compare(a.bandwidth,b.bandwidth);
            }
        });
        return variants.get(variants.size()-1);
    }

    private static String attr(String line, String key) {
        Matcher m=Pattern.compile("(?:^|[,])\\s*"+Pattern.quote(key)+"=([^,]+)").matcher(line.substring(line.indexOf(':')+1));
        return m.find() ? m.group(1).replace("\"", "").trim() : null;
    }

    private static long numberAttr(String line, String key, long fallback) {
        String s=attr(line,key);
        try { return s==null ? fallback : Long.parseLong(s); }
        catch (Exception e) { return fallback; }
    }

    private static String request(String address, String payload, String visitor,
                                  Client client, String userAgent) throws Exception {
        HttpURLConnection c=(HttpURLConnection)new URL(address).openConnection();
        c.setConnectTimeout(CONNECT_TIMEOUT_MS);
        c.setReadTimeout(READ_TIMEOUT_MS);
        c.setInstanceFollowRedirects(true);
        c.setRequestProperty("User-Agent", userAgent == null ? WATCH_UA : userAgent);
        c.setRequestProperty("Accept-Language", "en-US,en;q=0.9");
        c.setRequestProperty("Origin", "https://www.youtube.com");
        c.setRequestProperty("Referer", "https://www.youtube.com/");
        if (client != null && client.key.equals("visionos")) {
            c.setRequestProperty("X-Goog-Api-Format-Version", "2");
        }
        c.setRequestProperty("Accept", payload == null ? "text/html,application/json" : "application/json");
        if (visitor != null && visitor.length()>0) c.setRequestProperty("X-Goog-Visitor-Id", visitor);
        if (payload != null) {
            c.setRequestMethod("POST");
            c.setDoOutput(true);
            c.setRequestProperty("Content-Type", "application/json");
            if (client != null) {
                c.setRequestProperty("X-YouTube-Client-Name", client.id);
                c.setRequestProperty("X-YouTube-Client-Version", client.version);
            }
            byte[] data=payload.getBytes(StandardCharsets.UTF_8);
            try (OutputStream out=c.getOutputStream()) { out.write(data); }
        }
        int code=c.getResponseCode();
        InputStream in=code>=200 && code<300 ? c.getInputStream() : c.getErrorStream();
        if (in==null) throw new IllegalStateException("HTTP "+code);
        ByteArrayOutputStream out=new ByteArrayOutputStream();
        byte[] buffer=new byte[8192]; int n;
        try (InputStream src=in) { while((n=src.read(buffer))!=-1) out.write(buffer,0,n); }
        c.disconnect();
        if (code<200 || code>=300) throw new IllegalStateException("HTTP "+code);
        return out.toString("UTF-8");
    }

    private static String match(Pattern p, String text) {
        if (text == null) return null;
        Matcher m=p.matcher(text);
        return m.find() ? m.group(1) : null;
    }
}
