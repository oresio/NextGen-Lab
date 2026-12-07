# NexTv trailer extractor clean integration

## Runtime architecture

- `TmdbTrailerResolver` selects the English trailer ID from TMDB.
- `NexTv_trailer_extractor` is the only extractor implementation. It uses Android `HttpURLConnection` and `org.json`; it has no external extractor dependency.
- Media3 1.6.1 / ExoPlayer handles playback inside the existing hero video slot.
- The hero artwork, clearlogo, synopsis, dimensions, and five-second TV autoplay delay remain unchanged.

## Compatibility constraints

- Android 11 / Fire OS 8 is a required target.
- YouTube requests use English / US context (`hl=en`, `gl=US`, `Accept-Language: en-US`).
- No NewPipe, Sidstuga, YouTube Player, IFrame, or WebView integration is used by the trailer runtime.
- No Media3 version upgrade is introduced; 1.6.1 is compile-time API and the existing APK runtime.

## Validation

The test 68 workflow compiles the trailer sources against Media3 1.6.1, verifies the app-owned extractor is present in the generated DEX, replaces the trailer DEX in the exact test 50 base APK, signs it with the existing release certificate, and publishes the test APK plus SHA-256.
