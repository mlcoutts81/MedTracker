import java.util.Properties

plugins {
  alias(libs.plugins.android.application)
  alias(libs.plugins.compose.compiler)
  alias(libs.plugins.kotlin.serialization)
  alias(libs.plugins.ksp)
}

val keystorePropertiesFile = rootProject.file("keystore.properties")
val keystoreProperties = Properties().apply {
  if (keystorePropertiesFile.isFile) {
    keystorePropertiesFile.inputStream().use { load(it) }
  }
}

val releaseStoreFilePath: String? =
  (keystoreProperties.getProperty("storeFile") ?: System.getenv("SIGNING_STORE_FILE"))
    ?.trim()
    ?.takeIf { it.isNotEmpty() }
val releaseStorePassword: String? =
  (keystoreProperties.getProperty("storePassword") ?: System.getenv("SIGNING_STORE_PASSWORD"))
    ?.takeIf { it.isNotEmpty() }
val releaseKeyAlias: String? =
  (keystoreProperties.getProperty("keyAlias") ?: System.getenv("SIGNING_KEY_ALIAS"))
    ?.trim()
    ?.takeIf { it.isNotEmpty() }
val releaseKeyPassword: String? =
  (keystoreProperties.getProperty("keyPassword") ?: System.getenv("SIGNING_KEY_PASSWORD"))
    ?.takeIf { it.isNotEmpty() }
val resolvedReleaseStoreFile = releaseStoreFilePath?.let { rootProject.file(it) }
val hasValidReleaseKeystore: Boolean =
  resolvedReleaseStoreFile?.isFile == true &&
    releaseStorePassword != null &&
    releaseKeyAlias != null &&
    releaseKeyPassword != null

android {
  namespace = "com.coutts.medtracker"
  // Compose 1.13.0 / Material 3 1.5.0 AAR metadata requires compileSdk >= 37.1,
  // while targetSdk = 36 opts strictly into Android 16 (API 36) Play Store target behavior.
  compileSdk {
    version = release(37) {
      minorApiLevel = 1
    }
  }
  defaultConfig {
    applicationId = "com.coutts.medtracker"
    minSdk = 34
    targetSdk = 36
    versionCode = 210
    versionName = "2.1.0"
    testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"

    ndk {
      // Package full native debug symbols into app-release.aab for Play Console crash symbolication
      debugSymbolLevel = "FULL"
      // minSdk 34 targets modern 64-bit devices & emulators, ensuring 100% 16 KB (0x4000) ELF alignment
      abiFilters += listOf("arm64-v8a", "x86_64")
    }
  }

  flavorDimensions += "distribution"
  productFlavors {
    create("full") {
      dimension = "distribution"
      applicationId = "com.coutts.medtracker"
      resValue("string", "app_name", "MedTracker")
      buildConfigField("boolean", "IS_SUPPLEMENT_FLAVOR", "false")
      buildConfigField("boolean", "HAS_OCR_SCANNER", "true")
    }
    create("foss") {
      dimension = "distribution"
      applicationId = "com.coutts.medtracker"
      resValue("string", "app_name", "MedTracker")
      buildConfigField("boolean", "IS_SUPPLEMENT_FLAVOR", "false")
      buildConfigField("boolean", "HAS_OCR_SCANNER", "false")
    }
    create("play") {
      dimension = "distribution"
      applicationId = "com.coutts.suppletrack"
      resValue("string", "app_name", "SuppleTrack")
      buildConfigField("boolean", "IS_SUPPLEMENT_FLAVOR", "true")
      buildConfigField("boolean", "HAS_OCR_SCANNER", "true")
    }
  }

  signingConfigs {
    if (hasValidReleaseKeystore) {
      create("release") {
        storeFile = resolvedReleaseStoreFile
        storePassword = releaseStorePassword
        keyAlias = releaseKeyAlias
        keyPassword = releaseKeyPassword
      }
    }
  }

  buildTypes {
    release {
      isMinifyEnabled = true
      isShrinkResources = true
      vcsInfo.include = false
      if (hasValidReleaseKeystore) {
        signingConfig = signingConfigs.getByName("release")
      }
      ndk {
        debugSymbolLevel = "FULL"
      }
      proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
    }
  }

  dependenciesInfo {
    includeInApk = false
    includeInBundle = false
  }
  compileOptions {
    isCoreLibraryDesugaringEnabled = true
    sourceCompatibility = JavaVersion.VERSION_17
    targetCompatibility = JavaVersion.VERSION_17
  }
  buildFeatures {
    compose = true
    aidl = false
    buildConfig = true
    resValues = true
    shaders = false
  }

  packaging {
    jniLibs {
      useLegacyPackaging = false
    }
    resources {
      excludes += "/META-INF/{AL2.0,LGPL2.1}"
    }
  }
}

androidComponents {
  beforeVariants(selector().withBuildType("release")) { variantBuilder ->
    variantBuilder.hostTests[com.android.build.api.variant.HostTestBuilder.UNIT_TEST_TYPE]?.enable = true
  }
  // F-Droid FOSS flavor: strip unused transitive pre-API-34 / multiprocess JNI .so helpers so
  // app-foss-release.apk is 100% pure Kotlin/DEX with ZERO native lib/*.so blobs.
  onVariants(selector().withFlavor("distribution" to "foss")) { variant ->
    variant.packaging.jniLibs.excludes.add("**/*.so")
  }
}

kotlin {
  jvmToolchain(17)
}

dependencies {
  coreLibraryDesugaring(libs.android.desugarJdkLibs)

  val composeBom = platform(libs.androidx.compose.bom)
  implementation(composeBom)
  androidTestImplementation(composeBom)

  // Core Android, DataStore Preferences & Coroutines
  implementation(libs.androidx.core.ktx)
  implementation(libs.androidx.lifecycle.runtime.ktx)
  implementation(libs.androidx.activity.compose)
  implementation(libs.androidx.fragment.ktx)
  implementation(libs.androidx.appcompat)
  implementation(libs.androidx.biometric)
  implementation(libs.androidx.datastore.preferences)
  implementation(libs.kotlinx.coroutines.android)
  implementation(libs.kotlinx.serialization.json)

  // Arch Components
  implementation(libs.androidx.lifecycle.runtime.compose)
  implementation(libs.androidx.lifecycle.viewmodel.compose)

  // Room Database (100% local on-device storage)
  implementation(libs.androidx.room.runtime)
  implementation(libs.androidx.room.ktx)
  ksp(libs.androidx.room.compiler)

  // Compose Material 3 Expressive, Adaptive, Window Size Class, Graphics Shapes & Icons
  implementation(libs.androidx.compose.ui)
  implementation(libs.androidx.compose.ui.text)
  implementation(libs.androidx.compose.ui.tooling.preview)
  implementation(libs.androidx.compose.material3)
  implementation(libs.androidx.compose.material3.adaptive)
  implementation(libs.androidx.compose.material3.windowsizeclass)
  implementation(libs.androidx.window)
  implementation(libs.androidx.graphics.shapes)
  implementation(libs.androidx.compose.material.icons.extended)
  debugImplementation(libs.androidx.compose.ui.tooling)

  // Glance Material 3 (App Widgets)
  implementation("androidx.glance:glance-appwidget:1.1.1")
  implementation("androidx.glance:glance-material3:1.1.1")

  // Bundled 100% On-Device ML Kit Text Recognition (Zero Network) — scoped strictly to full & play
  "fullImplementation"(libs.google.mlkit.text.recognition)
  "playImplementation"(libs.google.mlkit.text.recognition)

  // Local unit tests
  testImplementation(libs.junit)
  testImplementation(libs.kotlinx.coroutines.test)
  testImplementation(libs.androidx.room.testing)

  // Instrumented tests
  androidTestImplementation(libs.androidx.compose.ui.test.junit4)
  debugImplementation(libs.androidx.compose.ui.test.manifest)
  androidTestImplementation(libs.androidx.test.core)
  androidTestImplementation(libs.androidx.test.ext.junit)
  androidTestImplementation(libs.androidx.test.runner)
  androidTestImplementation(libs.androidx.test.espresso.core)
}
