package app.nextv.trailer;

import android.util.Log;

import org.schabi.newpipe.extractor.NewPipe;
import org.schabi.newpipe.extractor.downloader.Downloader;
import org.schabi.newpipe.extractor.downloader.Request;
import org.schabi.newpipe.extractor.downloader.Response;
import org.schabi.newpipe.extractor.stream.AudioStream;
import org.schabi.newpipe.extractor.stream.StreamInfo;
import org.schabi.newpipe.extractor.stream.VideoStream;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * YouTube stream resolver backed by the official NewPipe Extractor library.
 * Network extraction is called only from the trailer worker thread.
 */
public final class NewPipeTrailerExtractor {
    private static final String TAG = "NexTvNewPipe";
    private static volatile boolean initialized;
    private static final Object INIT_LOCK = new Object();

    private NewPipeTrailerExtractor() {}

    public static TrailerPlaybackSourceV2 extract(String videoId, int maxHeight,
                                                   boolean h264Preferred) throws Exception {
        if (videoId == null || !videoId.matches("[A-Za-z0-9_-]{11}")) {
            throw new IllegalArgumentException("Invalid YouTube video ID");
        }
        ensureInitialized();

        String watchUrl = "https://www.youtube.com/watch?v=" + videoId;
        Log.i(TAG, "NewPipe extraction started id=" + videoId);
        StreamInfo info = StreamInfo.getInfo(watchUrl);

        List<VideoStream> progressive = new ArrayList<>();
        for (VideoStream stream : safe(info.getVideoStreams())) {
            if (stream != null && !stream.isVideoOnly() && stream.isUrl()
                    && isHttpUrl(stream.getContent())) {
                progressive.add(stream);
            }
        }
        VideoStream muxed = chooseVideo(progressive, maxHeight, h264Preferred);
        if (muxed != null) {
            String mime = mime(muxed.getFormat() == null ? null : muxed.getFormat().getMimeType(),
                    "video/mp4");
            Log.i(TAG, "NewPipe selected muxed stream id=" + videoId
                    + " height=" + muxed.getHeight() + " codec=" + muxed.getCodec());
            return new TrailerPlaybackSourceV2(muxed.getContent(), null,
                    mime, null, muxed.getHeight(), false);
        }

        List<VideoStream> videoOnly = new ArrayList<>();
        for (VideoStream stream : safe(info.getVideoOnlyStreams())) {
            if (stream != null && stream.isUrl() && isHttpUrl(stream.getContent())) {
                videoOnly.add(stream);
            }
        }
        if (videoOnly.isEmpty()) {
            for (VideoStream stream : safe(info.getVideoStreams())) {
                if (stream != null && stream.isUrl() && isHttpUrl(stream.getContent())) {
                    videoOnly.add(stream);
                }
            }
        }

        VideoStream video = chooseVideo(videoOnly, maxHeight, h264Preferred);
        AudioStream audio = chooseAudio(safe(info.getAudioStreams()));
        if (video != null && audio != null && audio.isUrl()
                && isHttpUrl(audio.getContent())) {
            String videoMime = mime(video.getFormat() == null ? null : video.getFormat().getMimeType(),
                    "video/mp4");
            String audioMime = mime(audio.getFormat() == null ? null : audio.getFormat().getMimeType(),
                    "audio/mp4");
            Log.i(TAG, "NewPipe selected separate streams id=" + videoId
                    + " height=" + video.getHeight() + " videoCodec=" + video.getCodec()
                    + " audioCodec=" + audio.getCodec());
            return new TrailerPlaybackSourceV2(video.getContent(), audio.getContent(),
                    videoMime, audioMime, video.getHeight(), false);
        }

        String hls = info.getHlsUrl();
        if (hls != null && isHttpUrl(hls)) {
            Log.i(TAG, "NewPipe selected HLS manifest id=" + videoId);
            return new TrailerPlaybackSourceV2(hls, null,
                    "application/x-mpegURL", null, 0, true);
        }

        throw new IllegalStateException("NewPipe returned no compatible HTTP video/audio stream"
                + " (video=" + videoOnly.size()
                + ", audio=" + safe(info.getAudioStreams()).size() + ")");
    }

    private static void ensureInitialized() {
        if (initialized) return;
        synchronized (INIT_LOCK) {
            if (initialized) return;
            NewPipe.init(new JdkDownloader());
            initialized = true;
            Log.i(TAG, "NewPipe Extractor initialized");
        }
    }

    private static VideoStream chooseVideo(List<VideoStream> streams, final int maxHeight,
                                           final boolean h264Preferred) {
        if (streams == null || streams.isEmpty()) return null;
        Collections.sort(streams, new Comparator<VideoStream>() {
            @Override public int compare(VideoStream a, VideoStream b) {
                int codec = Integer.compare(codecRank(a.getCodec(), h264Preferred),
                        codecRank(b.getCodec(), h264Preferred));
                if (codec != 0) return codec;
                int ah = a.getHeight(), bh = b.getHeight();
                int ac = heightClass(ah, maxHeight), bc = heightClass(bh, maxHeight);
                if (ac != bc) return Integer.compare(ac, bc);
                int height = Integer.compare(Math.min(ah, maxHeight), Math.min(bh, maxHeight));
                if (height != 0) return height;
                return Integer.compare(a.getBitrate(), b.getBitrate());
            }
        });
        return streams.get(streams.size() - 1);
    }

    private static AudioStream chooseAudio(List<AudioStream> streams) {
        if (streams == null || streams.isEmpty()) return null;
        List<AudioStream> usable = new ArrayList<>();
        for (AudioStream stream : streams) {
            if (stream != null && stream.isUrl() && isHttpUrl(stream.getContent())) {
                usable.add(stream);
            }
        }
        if (usable.isEmpty()) return null;
        Collections.sort(usable, new Comparator<AudioStream>() {
            @Override public int compare(AudioStream a, AudioStream b) {
                int codec = Integer.compare(audioCodecRank(a.getCodec()), audioCodecRank(b.getCodec()));
                if (codec != 0) return codec;
                return Integer.compare(a.getAverageBitrate(), b.getAverageBitrate());
            }
        });
        return usable.get(usable.size() - 1);
    }

    private static int codecRank(String codec, boolean h264Preferred) {
        if (!h264Preferred) return 1;
        String value = codec == null ? "" : codec.toLowerCase(Locale.ROOT);
        if (value.contains("avc") || value.contains("h264")) return 3;
        if (value.contains("vp9") || value.contains("vp09")) return 1;
        if (value.contains("av01") || value.contains("av1")) return 0;
        return 2;
    }

    private static int audioCodecRank(String codec) {
        String value = codec == null ? "" : codec.toLowerCase(Locale.ROOT);
        if (value.contains("mp4a") || value.contains("aac")) return 3;
        if (value.contains("opus")) return 1;
        return 2;
    }

    private static int heightClass(int height, int maxHeight) {
        if (height <= 0) return 0;
        return height <= maxHeight ? 2 : 1;
    }

    private static String mime(String value, String fallback) {
        return value == null || value.length() == 0 ? fallback : value;
    }

    private static boolean isHttpUrl(String value) {
        return value != null && (value.startsWith("https://") || value.startsWith("http://"));
    }

    private static <T> List<T> safe(List<T> value) {
        return value == null ? Collections.<T>emptyList() : value;
    }

    private static String joinHeaderValues(List<String> values) {
        StringBuilder result = new StringBuilder();
        for (String value : values) {
            if (value == null) continue;
            if (result.length() > 0) result.append(", ");
            result.append(value);
        }
        return result.toString();
    }

    private static final class JdkDownloader extends Downloader {
        @Override public Response execute(Request request) throws java.io.IOException {
            HttpURLConnection connection = null;
            try {
                connection = (HttpURLConnection) new URL(request.url()).openConnection();
                connection.setConnectTimeout(15000);
                connection.setReadTimeout(20000);
                connection.setInstanceFollowRedirects(true);
                connection.setRequestMethod(request.httpMethod());
                Map<String, List<String>> headers = request.headers();
                boolean hasRequestUserAgent = false;
                if (headers != null) {
                    for (Map.Entry<String, List<String>> entry : headers.entrySet()) {
                        if (entry.getKey() == null || entry.getValue() == null
                                || entry.getValue().isEmpty()) continue;
                        if ("User-Agent".equalsIgnoreCase(entry.getKey())) {
                            hasRequestUserAgent = true;
                        }
                        // NewPipe's YouTube clients require their exact client User-Agent.
                        // addRequestProperty() appended it to the generic Chrome UA above,
                        // producing a malformed/ambiguous multi-value User-Agent header.
                        connection.setRequestProperty(entry.getKey(),
                                joinHeaderValues(entry.getValue()));
                    }
                }
                if (!hasRequestUserAgent) {
                    connection.setRequestProperty("User-Agent",
                            "Mozilla/5.0 (Linux; Android 12; Android TV) AppleWebKit/537.36 Chrome/133.0.0.0 Safari/537.36");
                }
                byte[] body = request.dataToSend();
                if (body != null && body.length > 0) {
                    connection.setDoOutput(true);
                    try (OutputStream output = connection.getOutputStream()) {
                        output.write(body);
                    }
                }
                int status = connection.getResponseCode();
                InputStream input = status >= 400
                        ? connection.getErrorStream() : connection.getInputStream();
                String responseBody = "";
                if (input != null) {
                    ByteArrayOutputStream output = new ByteArrayOutputStream();
                    byte[] buffer = new byte[8192];
                    int count;
                    try (InputStream stream = input) {
                        while ((count = stream.read(buffer)) != -1) output.write(buffer, 0, count);
                    }
                    responseBody = output.toString("UTF-8");
                }
                Map<String, List<String>> responseHeaders = new LinkedHashMap<>();
                for (Map.Entry<String, List<String>> entry : connection.getHeaderFields().entrySet()) {
                    if (entry.getKey() != null && entry.getValue() != null) {
                        responseHeaders.put(entry.getKey(), new ArrayList<>(entry.getValue()));
                    }
                }
                String finalUrl = connection.getURL().toString();
                String contentType = connection.getContentType();
                if (finalUrl.contains("youtubei") || request.url().contains("youtubei")) {
                    String prefix = responseBody.length() > 240
                            ? responseBody.substring(0, 240) : responseBody;
                    Log.i(TAG, "YouTube Innertube response status=" + status
                            + " contentType=" + contentType
                            + " finalUrl=" + finalUrl
                            + " bodyPrefix=" + prefix.replaceAll("\\s+", " "));
                }
                return new Response(status, connection.getResponseMessage(),
                        responseHeaders, responseBody, finalUrl);
            } finally {
                if (connection != null) connection.disconnect();
            }
        }
    }
}
