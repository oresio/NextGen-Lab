package app.nextv.trailer;

/** Resolved YouTube source. A null audioUrl means the video URL is already muxed or is HLS. */
public final class TrailerPlaybackSourceV2 {
    public final String videoUrl;
    public final String audioUrl;
    public final String videoMimeType;
    public final String audioMimeType;
    public final int height;
    public final boolean hls;

    public TrailerPlaybackSourceV2(String videoUrl, String audioUrl,
                                   String videoMimeType, String audioMimeType,
                                   int height, boolean hls) {
        if (videoUrl == null || videoUrl.length() == 0) {
            throw new IllegalArgumentException("videoUrl is required");
        }
        this.videoUrl = videoUrl;
        this.audioUrl = audioUrl;
        this.videoMimeType = videoMimeType;
        this.audioMimeType = audioMimeType;
        this.height = height;
        this.hls = hls;
    }

    public boolean hasSeparateAudio() {
        return audioUrl != null && audioUrl.length() > 0;
    }
}
