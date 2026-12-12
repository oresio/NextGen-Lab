#!/usr/bin/env bash
set -euo pipefail

# Builds the standalone WeatherClock Compose source into DEX classes.
# This stage intentionally does not patch lambda-01: its existing IconButton
# wrapper must be removed at the RootNavBar call site, not merely hidden.
ROOT="$(cd "$(dirname "$0")/../.." && pwd)"
WORK="${RUNNER_TEMP:-/tmp}/weather-clock-build"
SRC="$ROOT/tools/weather-clock/WeatherClock.kt"
mkdir -p "$WORK/app/src/main/kotlin/com/nextv/weatherclock" "$WORK/app/src/main"
cp "$SRC" "$WORK/app/src/main/kotlin/com/nextv/weatherclock/WeatherClock.kt"

cat > "$WORK/settings.gradle.kts" <<'GRADLE'
pluginManagement { repositories { google(); mavenCentral(); gradlePluginPortal() } }
dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories { google(); mavenCentral() }
}
rootProject.name = "WeatherClockCompiler"
include(":app")
GRADLE

cat > "$WORK/build.gradle.kts" <<'GRADLE'
plugins {
    id("com.android.application") version "8.5.2" apply false
    id("org.jetbrains.kotlin.android") version "1.9.24" apply false
}
GRADLE

cat > "$WORK/app/build.gradle.kts" <<'GRADLE'
plugins {
    id("com.android.library")
    id("org.jetbrains.kotlin.android")
}
android {
    namespace = "com.nextv.weatherclock"
    compileSdk = 35
    defaultConfig { minSdk = 23 }
    buildFeatures { compose = true }
    composeOptions { kotlinCompilerExtensionVersion = "1.5.14" }
}
kotlin { jvmToolchain(17) }
dependencies {
    implementation("androidx.compose.runtime:runtime:1.6.8")
    implementation("androidx.compose.ui:ui:1.6.8")
    implementation("androidx.compose.foundation:foundation:1.6.8")
    implementation("androidx.compose.material3:material3:1.2.1")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.8.1")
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
find "$WORK/classes" -name '*.class' -print0 | xargs -0 -r -n1 echo
echo "WeatherClock AAR compiled successfully: $AAR"
echo "NOTE: DEX merge and lambda-01 call-site patch are separate gated steps."
