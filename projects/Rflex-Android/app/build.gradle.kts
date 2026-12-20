plugins {
 id("com.android.application")
 id("org.jetbrains.kotlin.android")
 id("org.jetbrains.kotlin.plugin.compose")
}
android {
 compileOptions {
  sourceCompatibility = JavaVersion.VERSION_17
  targetCompatibility = JavaVersion.VERSION_17
 }

 namespace = "com.rflex.iptv"
 compileSdk = 36
 defaultConfig {
  applicationId = "com.rflex.iptv"
  minSdk = 23
  targetSdk = 35
  versionCode = 104
  versionName = "0.01.04"
  buildConfigField("String", "TMDB_API_KEY", "\""+ (System.getenv("TMDB_API_KEY") ?: "") + "\"")
  buildConfigField("String", "OMDB_API_KEY", "\""+ (System.getenv("OMDB_API_KEY") ?: "") + "\"")
 }
 signingConfigs {
  create("release") {
   storeFile = file(System.getenv("RFLEX_KEYSTORE_FILE") ?: error("RFLEX_KEYSTORE_FILE is missing"))
   storePassword = System.getenv("RFLEX_KEYSTORE_PASSWORD") ?: error("RFLEX_KEYSTORE_PASSWORD is missing")
   keyAlias = System.getenv("RFLEX_KEY_ALIAS") ?: error("RFLEX_KEY_ALIAS is missing")
   keyPassword = System.getenv("RFLEX_KEY_PASSWORD") ?: error("RFLEX_KEY_PASSWORD is missing")
  }
 }
 buildTypes {
  getByName("release") {
   signingConfig = signingConfigs.getByName("release")
   isMinifyEnabled = false
  }
 }
 kotlinOptions {
  jvmTarget = "17"
 }
 buildFeatures { compose = true; buildConfig = true }
}
dependencies {
 implementation(platform("androidx.compose:compose-bom:2024.12.01"))
 implementation("androidx.activity:activity-compose:1.10.0")
 implementation("androidx.lifecycle:lifecycle-runtime-compose:2.8.7")
 implementation("androidx.compose.ui:ui")
 implementation("androidx.compose.material3:material3")
 implementation("androidx.compose.material:material-icons-extended")
 implementation("androidx.tv:tv-material:1.0.0")
 // Keep every Media3 module on the same version to avoid runtime/API mismatches.
 val media3Version = "1.6.1"
 implementation("androidx.media3:media3-exoplayer:$media3Version")
 implementation("androidx.media3:media3-exoplayer-hls:$media3Version")
 implementation("androidx.media3:media3-exoplayer-dash:$media3Version")
 implementation("androidx.media3:media3-exoplayer-rtsp:$media3Version")
 implementation("androidx.media3:media3-ui:$media3Version")
 implementation("androidx.media3:media3-session:$media3Version")
 implementation("io.coil-kt:coil-compose:2.7.0")
 implementation("com.squareup.okhttp3:okhttp:4.12.0")
 implementation("androidx.security:security-crypto:1.1.0-alpha06")
}
