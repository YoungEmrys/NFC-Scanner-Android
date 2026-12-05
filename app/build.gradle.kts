plugins { id("com.android.application"); id("org.jetbrains.kotlin.android") }
android {
 namespace = "com.youngemrys.nfcscanner"
 compileSdk = 35
 defaultConfig { applicationId = "com.youngemrys.nfcscanner"; minSdk = 23; targetSdk = 35; versionCode = 4; versionName = "1.3" }

 compileOptions {
  sourceCompatibility = JavaVersion.VERSION_17
  targetCompatibility = JavaVersion.VERSION_17
 }

 kotlinOptions {
  jvmTarget = "17"
 }
 signingConfigs {
  create("release") {
   val ksPath = System.getenv("NFC_KEYSTORE_PATH")
   if (!ksPath.isNullOrBlank()) {
    storeFile = file(ksPath)
    storePassword = System.getenv("NFC_KEYSTORE_PASSWORD")
    keyAlias = System.getenv("NFC_KEY_ALIAS")
    keyPassword = System.getenv("NFC_KEY_PASSWORD")
   }
  }
 }
 buildTypes {
  getByName("release") {
   signingConfig = signingConfigs.getByName("release")
   isMinifyEnabled = false
  }
 }
}


dependencies { implementation("com.google.zxing:core:3.5.3") }
