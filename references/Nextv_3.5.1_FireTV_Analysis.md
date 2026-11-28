# NexTv 3.5.1 — Fire TV investigation

## Scope
This report concerns only the extracted NexTv 3.5.1 APK stored at `references/Nextv_3.5.1_APK_Extract.zip`. It is a reference-only investigation. It does not modify or replace NexTv 3.1.8.

## Inspection run
- GitHub Actions workflow: `.github/workflows/nextv351-firetv-inspect.yml`
- Successful run: https://github.com/oresio/NextGen-Lab/actions/runs/46089900602
- Artifact: `nextv351-firetv-inspection`
- Apktool decoded the manifest, resources and all four DEX files.
- JADX produced partial source output for 31,875 source files; it reported 65 decompilation errors. The workflow was adjusted to preserve partial output instead of treating JADX's non-zero exit as a total failure.

## Distribution/build identity
The decoded manifest identifies:
- Android package: `com.dcsapp.iptv`
- Main activity: `fr.nextv.atv.foundation.TvActivity`
- Application class: `fr.nextv.atv.foundation.TvApplication`
- Application metadata: `build-type=google`
- Decompiled application metadata repeatedly identifies the compiled variant as `tv_googleRelease`.

This is direct evidence that the supplied APK is a Google build, not an Amazon/Fire TV store build.

## Google Play licensing dependency
The manifest registers `com.pairip.licensecheck.LicenseContentProvider`. Its `onCreate()` calls `LicenseClient.initializeLicenseCheck()`.

The recovered `LicenseClient` source shows that it binds to:
- Package: `com.android.vending`
- Service: `com.android.vending.licensing.ILicensingService`

When the licensing service cannot be bound after retries, the client launches its error activity. The displayed message asks the user to enable Google Play. This explains the Fire OS startup error.

This is an app-distribution/licensing check, not merely an optional Google Play Services utility. This investigation will not remove or bypass that licensing protection. A legitimate Fire TV build requires the publisher's Amazon-specific build and valid distribution/licensing configuration, or the original project and authorization to produce that build.

## Amazon-related code present
The manifest also includes Amazon IAP receiver/activity declarations, and the bundled RevenueCat SDK contains Amazon purchase classes and an `AMAZON` store enum. However, the same SDK contains explicit API-key/store compatibility validation, and the app manifest still declares the Google build. Presence of Amazon SDK code does not establish that this Google APK is an Amazon build.

## Other Google dependencies
The manifest also contains Google Play Billing declarations, Firebase Auth/Remote Config/Crashlytics/Analytics/Installations components, Credential Provider Play Services, and Google sign-in components. These are additional compatibility dependencies, but the PairIP licensing provider is the first confirmed startup blocker.

## Visual resources recovered
- `ic_banner.png`: 320×180; pale background with a dark grey “Nex” wordmark and purple “Tv”.
- `ic_launcher.png`: 160×160; same wordmark treatment on a pale background.
- `default_background.jpg`: scenic mountain/lake image, portrait orientation.
- Separate media capability assets include Dolby Vision, DTS and Dolby Digital Plus artwork.

The application UI is largely Jetpack Compose. The extracted resources do not contain complete static screen layouts or screenshots, so the launcher/banner assets alone are not sufficient to reproduce the actual home, catalogue, details or player screens.

## Next legitimate step
Request the publisher's Amazon/Fire TV distribution build (or original Gradle project with the Amazon flavor and its valid licensing/store configuration). Meanwhile, continue source-level study of non-protected UI, metadata and player behavior as reference material for NexTv 3.1.8.
