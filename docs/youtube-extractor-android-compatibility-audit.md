# YouTube extractor — Android compatibility audit

Branch: `feature/youtube-extractor-android-compatible`

## Scope

This extractor is exclusively for YouTube trailer playback. It must not request or read device location, GPS coordinates, network-location providers, or Android location permissions. The YouTube InnerTube request must not force a content-country value.

## Changes applied

- The advanced `SidstugaCompatibleExtractor` now uses the YouTube `WEB` InnerTube client as its primary profile and `VISIONOS` as a fallback.
- Removed the Android 14 / SDK 34 and iOS app-client spoofing profiles from the advanced extractor.
- Removed the fixed `gl=US` country field from InnerTube requests.
- The legacy `YouTubeTrailerExtractor` was also changed to use the WEB client and no longer sends Android 14 / SDK 34 or `gl=US`.
- The request language `hl=en` remains a language preference only. It is not device geolocation.
- The `VISITOR_DATA` value is YouTube session/context data returned by YouTube; it is not GPS or a device coordinate.

## Compatibility approach

- Keep extractor implementation in Java and use platform networking / JSON APIs already available to the app.
- Do not require Google Play Services, Android location services, Android 13+ APIs, or a modern Android SDK at runtime.
- Keep all HTTP and parsing work off the UI thread.
- Let the existing Media3 runtime own playback. The extractor only resolves and describes YouTube streams.
- Prefer progressive MP4 with audio and video in one stream when genuinely available; otherwise return explicit audio/video stream metadata or HLS. Do not silently treat video-only as muxed.
- Keep HTTP headers used for extraction and playback consistent where the YouTube CDN requires it.

## Findings requiring follow-up before integration

1. The advanced extractor currently ignores formats that have `signatureCipher` / `cipher` instead of a resolved `url`. It does not yet implement signature deciphering.
2. It ranks candidates using a simple `n=` URL check, but does not implement YouTube's current throttling-parameter transformation. A reachable URL probe does not guarantee playback.
3. Its current progressive-format path assumes that entries in `formats` are muxed video. The parser must verify audio presence / itag characteristics before marking a stream as muxed.
4. Separate audio and video streams cannot be handed to ExoPlayer as a single ordinary progressive source. The integration must either use a supported adaptive manifest or explicitly build a compatible Media3 merging/period pipeline. The existing app's Media3 version and API surface must be respected.
5. The HLS manifest fallback must retain the matching client User-Agent and required request headers through playback; returning only a URL may be insufficient.
6. YouTube may require a Proof of Origin Token (PO Token) for some clients/streams. This is a YouTube-side restriction, not an Android geolocation requirement.
7. The WEB client version is currently a fallback constant. It should be extracted from the current YouTube watch page/service-worker data where possible, with the constant used only as fallback.

## NewPipe research notes

The current NewPipe Extractor source uses an explicit WEB client request profile and a VISIONOS profile. Its release notes document removal of Android and iOS client request helpers because the corresponding PO-token generation is no longer available. This supports avoiding the old Android/iOS spoofed profiles in this standalone implementation.

NewPipe's latest release line also raises its Java source/target compatibility to Java 17. That library should therefore not be dropped directly into the Android 11 runtime without a deliberate compatibility and desugaring assessment. The NexTv extractor remains standalone Java for now.

## Validation still required

- Compile the extractor against the actual NexTv trailer patch toolchain.
- Run extraction-only tests for the five existing trailer IDs:
  - `P3uI5sLosKU`
  - `AyIZ9tiiN8I`
  - `vfTiEyJTcjU`
  - `84o1Q6fB20k`
  - `YbBAb0FxDbU`
- Record status, client profile, playability status, stream type, MIME, codecs, height, audio presence, and CDN probe result. Never log full signed stream URLs or tokens.
- Test on Android 11 / Fire OS 8 and at least one newer Android TV version before enabling banner playback.
- Confirm the final APK requests no location permissions and that no extractor code reads device location.

No claim of successful extraction or playback is made by this audit until those tests pass.
