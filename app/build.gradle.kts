plugins { id("com.android.application"); id("org.jetbrains.kotlin.android") }
android {
    namespace = "com.i20.launcher"
    compileSdk = 35
    defaultConfig { applicationId = "com.i20.launcher"; minSdk = 26; targetSdk = 28 /* teyp Android 10: Wi-Fi yalnızca 28 ve altını hedefleyen uygulamadan açılıp kapanır */; versionCode = 31; versionName = "3.5" }
    // Teype kurulan sürüm: hata ayıklama kapalı ve küçültülmüş. Eski kurulumun üstüne kurulabilsin diye aynı anahtar.
    buildTypes { release { isMinifyEnabled = true; isShrinkResources = true; signingConfig = signingConfigs.getByName("debug"); proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro") } }
    androidResources { noCompress += "bin" }
    compileOptions { sourceCompatibility = JavaVersion.VERSION_17; targetCompatibility = JavaVersion.VERSION_17 }
    lint { disable += "ExpiredTargetSdkVersion" }
}
kotlin { compilerOptions { jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17) } }

dependencies { implementation(files("libs/tether.jar")) }
