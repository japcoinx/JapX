import com.google.gms.googleservices.GoogleServicesPlugin.MissingGoogleServicesStrategy

plugins {
  alias(libs.plugins.android.application)
  alias(libs.plugins.kotlin.compose)
  alias(libs.plugins.google.devtools.ksp)
  alias(libs.plugins.roborazzi)
  alias(libs.plugins.secrets)
  alias(libs.plugins.google.services)
}

android {
  namespace = "com.example"
  compileSdk { version = release(36) { minorApiLevel = 1 } }

  defaultConfig {
    applicationId = "com.aistudio.japx.rxtz"
    minSdk = 28
    targetSdk = 36
    versionCode = 11
    versionName = "11.0"

    testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    val defaultApiBaseUrl = "https://ohq7kl23r2.execute-api.us-east-1.amazonaws.com/prod/Japx"
    val configuredApiBaseUrl = ((project.findProperty("API_BASE_URL") as? String)
      ?: System.getenv("API_BASE_URL")
      ?: (project.findProperty("VIBELY_API_BASE_URL") as? String)
      ?: System.getenv("VIBELY_API_BASE_URL")
      ?: defaultApiBaseUrl).trim()
    val normalizedApiBaseUrl = when {
      configuredApiBaseUrl.isBlank() -> ""
      configuredApiBaseUrl.endsWith("/") -> configuredApiBaseUrl
      else -> "$configuredApiBaseUrl/"
    }
    buildConfigField("String", "API_BASE_URL", "\"$normalizedApiBaseUrl\"")
    buildConfigField("String", "VIBELY_API_BASE_URL", "\"$normalizedApiBaseUrl\"")
    buildConfigField("String", "TURNKEY_ORGANIZATION_ID", "\"6dd9f69d-a22e-47cc-b521-a80456520b08\"")
    buildConfigField("String", "DEFAULT_TURNKEY_AUTH_PROXY_CONFIG_ID", "\"01a24191-c80b-7ba5-b04c-f7ed52f00098\"")
    buildConfigField("String", "DEFAULT_TURNKEY_RP_ID", "\"aistudio.japx.app\"")
    val defaultDaoSolanaTreasury = "7AyX49YBLEBT8YQ4YgpfrzcXyUCaevwSnYEvDTUjhzCK"
    val defaultDaoEthereumTreasury = "0x3c69d9f4E22d4C2D51817075C12229fbFE7B78f8"
    val configuredDaoSolanaTreasury = ((project.findProperty("DAO_TREASURY_SOLANA") as? String)
      ?: System.getenv("DAO_TREASURY_SOLANA")
      ?: defaultDaoSolanaTreasury).trim()
    val configuredDaoEthereumTreasury = ((project.findProperty("DAO_TREASURY_ETHEREUM") as? String)
      ?: System.getenv("DAO_TREASURY_ETHEREUM")
      ?: defaultDaoEthereumTreasury).trim()
    buildConfigField("String", "DAO_TREASURY_SOLANA", "\"$configuredDaoSolanaTreasury\"")
    buildConfigField("String", "DAO_TREASURY_ETHEREUM", "\"$configuredDaoEthereumTreasury\"")
  }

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
      isMinifyEnabled = false
      proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
      signingConfig = signingConfigs.getByName("release")
    }
    debug {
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
}

// Configure the Secrets Gradle Plugin to use .env and .env.example files
// to match the convention used in Web projects.
secrets {
  propertiesFileName = ".env"
  defaultPropertiesFileName = ".env.example"
}

googleServices {
  missingGoogleServicesStrategy = MissingGoogleServicesStrategy.WARN
}


// Some unused dependencies are commented out below instead of being removed.
// This makes it easy to add them back in the future if needed.
dependencies {
  implementation(platform(libs.androidx.compose.bom))
  implementation(platform(libs.firebase.bom))
  // implementation(libs.accompanist.permissions)
  implementation(libs.androidx.activity.compose)
  implementation(libs.androidx.camera.camera2)
  implementation(libs.androidx.camera.core)
  implementation(libs.androidx.camera.lifecycle)
  implementation(libs.androidx.camera.view)
  // implementation(libs.androidx.camera.video)
  implementation(libs.androidx.compose.material.icons.core)
  implementation(libs.androidx.compose.material.icons.extended)
  implementation(libs.androidx.compose.material3)
  implementation(libs.androidx.compose.ui)
  implementation(libs.androidx.compose.ui.graphics)
  implementation(libs.androidx.compose.ui.tooling.preview)
  implementation(libs.androidx.core.ktx)
  // implementation(libs.solana.sdk)
  implementation("com.google.mlkit:barcode-scanning:17.2.0")
  implementation("com.google.guava:guava:32.1.3-android")
  // implementation(libs.androidx.datastore.preferences)
  implementation(libs.androidx.lifecycle.runtime.compose)
  implementation(libs.androidx.lifecycle.runtime.ktx)
  implementation(libs.androidx.lifecycle.viewmodel.compose)
  implementation(libs.androidx.navigation.compose)
  implementation(libs.androidx.room.ktx)
  implementation(libs.androidx.room.runtime)
  implementation(libs.coil.compose)
  implementation(libs.converter.moshi)
  implementation(libs.firebase.ai)
  implementation(libs.firebase.appcheck.recaptcha)
  implementation(libs.firebase.appcheck.debug)
  implementation(libs.kotlinx.coroutines.android)
  implementation(libs.kotlinx.coroutines.core)
  // implementation(libs.logging.interceptor)
  implementation(libs.media3.exoplayer)
  implementation(libs.media3.ui)
  implementation(libs.moshi.kotlin)
  implementation(libs.okhttp)
  // implementation(libs.play.services.location)
  implementation(libs.retrofit)
  
  implementation(libs.vico.compose)
  implementation(libs.vico.compose.m3)
  implementation(libs.vico.core)
  implementation(libs.turnkey.sdk.kotlin)
  implementation(libs.zxing.core)
  implementation(libs.livekit.android)
  
  testImplementation(libs.androidx.compose.ui.test.junit4)
  testImplementation(libs.androidx.core)
  testImplementation(libs.androidx.junit)
  testImplementation(libs.junit)
  testImplementation(libs.kotlinx.coroutines.test)
  testImplementation(libs.robolectric)
  testImplementation(libs.roborazzi)
  testImplementation(libs.roborazzi.compose)
  testImplementation(libs.roborazzi.junit.rule)
  androidTestImplementation(platform(libs.androidx.compose.bom))
  androidTestImplementation(libs.androidx.compose.ui.test.junit4)
  androidTestImplementation(libs.androidx.espresso.core)
  androidTestImplementation(libs.androidx.junit)
  androidTestImplementation(libs.androidx.runner)
  debugImplementation(libs.androidx.compose.ui.test.manifest)
  debugImplementation(libs.androidx.compose.ui.tooling)
  "ksp"(libs.androidx.room.compiler)
  // "ksp"(libs.moshi.kotlin.codegen)
}
