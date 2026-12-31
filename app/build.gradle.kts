import java.util.Properties
plugins {
  alias(libs.plugins.android.application)
  alias(libs.plugins.kotlin.compose)
}

// A release tag such as v3.2.5 sets the version; other builds use the fallback.
val appVersion = System.getenv("GITHUB_REF_NAME").orEmpty().removePrefix("v")
  .takeIf { it.matches(Regex("\\d+\\.\\d{1,2}\\.\\d{1,2}")) }
  // A manual release run has the branch as its ref name, so read the tag typed into the form.
  ?: System.getenv("GITHUB_EVENT_PATH")?.let { File(it) }?.takeIf { it.isFile }?.readText()
    ?.let { Regex("\"tag\"\\s*:\\s*\"v(\\d+\\.\\d{1,2}\\.\\d{1,2})\"").find(it)?.groupValues?.get(1) }
  ?: "1.0.0"
val versionParts = appVersion.split(".").map { it.toInt() }

android {
  namespace = "com.example"
  compileSdk { version = release(37) { minorApiLevel = 0 } }

  defaultConfig {
    applicationId = "com.aistudio.lumen.xkrqmp"
    minSdk = 26
    targetSdk = 37
    // The offset keeps 1.x installable over the earlier 3.x builds.
    versionCode = 100_000 + versionParts[0] * 10_000 + versionParts[1] * 100 + versionParts[2]
    versionName = appVersion

    testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"

    // Phones and tablets only; x86 emulators are left out to keep the APK small.
    ndk { abiFilters += listOf("arm64-v8a", "armeabi-v7a") }

    // Optional built-in subtitle key; empty means the app asks for one
    val supabase = Properties().apply {
      rootProject.file("supabase.properties").takeIf { it.exists() }?.inputStream()?.use { load(it) }
    }
    for (name in listOf("SUPABASE_URL", "SUPABASE_KEY")) {
      buildConfigField("String", name, "\"${supabase.getProperty(name, "").trim()}\"")
    }
    buildConfigField("String", "SUBDL_API_KEY", "\"${System.getenv("SUBDL_API_KEY").orEmpty()}\"")
  }

  // Do not remove or modify these signingConfigs. They are necessary for building, installing,
  // and updating Android apps in AI Studio.
  signingConfigs {
    create("release") {
      val keystorePath = System.getenv("KEYSTORE_PATH") ?: "${rootDir}/my-upload-key.jks"
      storeFile = file(keystorePath)
      storePassword = System.getenv("STORE_PASSWORD")
      keyAlias = "upload"
      keyPassword = System.getenv("KEY_PASSWORD")
    }
    create("debugConfig") {
      storeFile = file("${rootDir}/debug.keystore")
      storePassword = "android"
      keyAlias = "androiddebugkey"
      keyPassword = "android"
    }
  }

  buildTypes {
    release {
      isCrunchPngs = false
      isMinifyEnabled = true
      isShrinkResources = true
      proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
      // Do not remove or modify this signingConfig assignment. It is necessary for Android apps in
      // AI Studio.
      signingConfig = signingConfigs.getByName("release")
    }
    debug {
      // Do not remove or modify this signingConfig assignment. It is necessary for Android apps in
      // AI Studio.
      signingConfig = signingConfigs.getByName("debugConfig")
    }
  }
  compileOptions {
    sourceCompatibility = JavaVersion.VERSION_11
    targetCompatibility = JavaVersion.VERSION_11
  }
  buildFeatures {
    compose = true
    buildConfig = true
  }
  testOptions { unitTests { isIncludeAndroidResources = true } }
  dependenciesInfo {
    includeInApk = false
    includeInBundle = true
  }
}

dependencies {
  implementation(platform(libs.androidx.compose.bom))
  implementation(libs.androidx.activity.compose)
  implementation(libs.androidx.compose.material3)
  implementation(libs.androidx.compose.material3.windowsize)
  implementation(libs.androidx.compose.ui)
  implementation(libs.androidx.compose.ui.graphics)
  implementation(libs.androidx.core.ktx)
  implementation(libs.androidx.datastore.preferences)
  implementation(libs.androidx.lifecycle.runtime.compose)
  implementation(libs.androidx.lifecycle.runtime.ktx)
  implementation(libs.androidx.lifecycle.viewmodel.compose)
  implementation(libs.coil.compose)
  implementation(libs.haze)
  implementation(libs.androidx.window)
  implementation(libs.androidx.camera.camera2)
  implementation(libs.androidx.camera.lifecycle)
  implementation(libs.androidx.camera.view)
  implementation(libs.zxing.core)
  implementation(libs.lottie.compose)
  implementation("com.squareup.okhttp3:okhttp:4.12.0")
  implementation(libs.androidx.media3.exoplayer)
  implementation(libs.media3.ffmpeg)
  implementation(libs.androidx.media3.session)
  implementation(libs.androidx.media3.ui.compose)
  implementation(libs.kotlinx.coroutines.android)
  testImplementation(libs.androidx.compose.ui.test.junit4)
  testImplementation(libs.androidx.core)
  testImplementation(libs.androidx.junit)
  testImplementation(libs.junit)
  testImplementation(libs.kotlinx.coroutines.test)
  testImplementation(libs.robolectric)
  androidTestImplementation(platform(libs.androidx.compose.bom))
  androidTestImplementation(libs.androidx.compose.ui.test.junit4)
  androidTestImplementation(libs.androidx.espresso.core)
  androidTestImplementation(libs.androidx.junit)
  androidTestImplementation(libs.androidx.runner)
  debugImplementation(libs.androidx.compose.ui.test.manifest)
}
