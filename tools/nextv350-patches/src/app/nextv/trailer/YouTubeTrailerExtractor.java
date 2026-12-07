package app.nextv.trailer;

/**
 * Compatibility facade used by the existing NexTv trailer code.
 * All YouTube extraction is handled by the app-owned InnerTube implementation.
 * Call from a worker thread.
 */
public final class YouTubeTrailerExtractor {
    private YouTubeTrailerExtractor() {}

    public static String extract(String videoId) throws Exception {
        TrailerPlaybackSourceV2 source =
                YouTubeInnerTubeExtractor.extract(videoId, 720, true);
        return source == null ? null : source.videoUrl;
    }
}
