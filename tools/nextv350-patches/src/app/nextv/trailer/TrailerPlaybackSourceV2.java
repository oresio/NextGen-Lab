package app.nextv.trailer;

/** Resolved YouTube source. A null audioUrl means the video URL is already muxed or is HLS. */
public final class TrailerPlaybackSourceV2 {
    public final String videoUrl;
    public final String audioUrl;
    public final String videoMimeType;
    public final String audioMimeType;
    public final int height;
    public final boolean hls;
    public final int itag;
    public final int fps;
    public final String formatOrigin;
    public final String client;
    public final boolean urlHasN;

    public TrailerPlaybackSourceV2(String videoUrl, String audioUrl,
                                   String videoMimeType, String audioMimeType,
                                   int height, boolean hls) {
        this(videoUrl, audioUrl, videoMimeType, audioMimeType, height, hls,
                -1, 0, "unknown", "unknown");
    }

    public TrailerPlaybackSourceV2(String videoUrl, String audioUrl,
                                   String videoMimeType, String audioMimeType,
                                   int height, boolean hls, int itag, int fps,
                                   String formatOrigin, String client) {
        if (videoUrl == null || videoUrl.length() == 0) {
            throw new IllegalArgumentException("videoUrl is required");
        }
        this.videoUrl = videoUrl;
        this.audioUrl = audioUrl;
        this.videoMimeType = videoMimeType;
        this.audioMimeType = audioMimeType;
        this.height = height;
        this.hls = hls;
        this.itag = itag;
        this.fps = fps;
        this.formatOrigin = formatOrigin;
        this.client = client;
        this.urlHasN = hasQueryParameter(videoUrl, "n");
    }

    private static boolean hasQueryParameter(String address, String key) {
        try {
            String query = android.net.Uri.parse(address).getQuery();
            if (query == null) return false;
            for (String part : query.split("&")) {
                int equals = part.indexOf('=');
                String name = equals >= 0 ? part.substring(0, equals) : part;
                if (key.equals(name)) return true;
            }
        } catch (Exception ignored) {}
        return false;
    }

    public boolean hasSeparateAudio() {
        return audioUrl != null && audioUrl.length() > 0;
    }
}
