#!/usr/bin/env bash
set -euo pipefail

# Compile WeatherClock as a plain Android library. This module has no Kotlin,
# Compose compiler, Compose runtime, AndroidView or composable entry point.
ROOT="$(cd "$(dirname "$0")/../.." && pwd)"
WORK="${RUNNER_TEMP:-/tmp}/weather-clock-build"
SRC="$ROOT/tools/weather-clock/WeatherClock.java"
mkdir -p "$WORK/app/src/main/java/com/nextv/weatherclock"
cp "$SRC" "$WORK/app/src/main/java/com/nextv/weatherclock/WeatherClock.java"

cat > "$WORK/settings.gradle.kts" <<'GRADLE'
pluginManagement { repositories { google(); mavenCentral(); gradlePluginPortal() } }
dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories { google(); mavenCentral() }
}
rootProject.name = "WeatherClockNative"
include(":app")
GRADLE

cat > "$WORK/build.gradle.kts" <<'GRADLE'
plugins {
    id("com.android.library") version "8.5.2" apply false
}
GRADLE

cat > "$WORK/app/build.gradle.kts" <<'GRADLE'
plugins { id("com.android.library") }
android {
    namespace = "com.nextv.weatherclock"
    compileSdk = 35
    defaultConfig { minSdk = 23 }
}
GRADLE

cat > "$WORK/app/src/main/AndroidManifest.xml" <<'XML'
<manifest xmlns:android="http://schemas.android.com/apk/res/android">
    <uses-permission android:name="android.permission.INTERNET"/>
</manifest>
XML

printf "android.useAndroidX=true\nandroid.suppressUnsupportedCompileSdk=35\n" > "$WORK/gradle.properties"
cd "$WORK"
gradle --no-daemon :app:assembleRelease
AAR="$WORK/app/build/outputs/aar/app-release.aar"
test -s "$AAR"
mkdir -p "$WORK/aar"
unzip -q "$AAR" -d "$WORK/aar"
test -s "$WORK/aar/classes.jar"
mkdir -p "$WORK/classes"
(cd "$WORK/classes" && jar xf "$WORK/aar/classes.jar")
if grep -R -a -E 'androidx/compose|Composable|Composer|AndroidView' "$WORK/classes"; then
  echo "ERRO: foi encontrada uma dependência Compose no WeatherClock." >&2
  exit 1
fi
echo "WeatherClock nativo compilado sem Compose: $AAR"
