import java.util.Properties

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}
android {
    namespace = "pk.husnexa.phoneustad"
    compileSdk = 35
    buildToolsVersion = "35.0.0"
    defaultConfig {
        applicationId = "pk.husnexa.phoneustad"
        minSdk = 26
        targetSdk = 35
        // For testing an update: -PtestCode=3 -PtestName=0.3 -PtestServer=http://10.0.2.2:8123/
        val server = findProperty("testServer") as String?
        versionCode = (findProperty("testCode") as String?)?.toInt() ?: 11
        versionName = findProperty("testName") as String? ?: "0.11"
        buildConfigField("String", "UPDATE_API", "\"${server?.plus("latest") ?: "https://api.github.com/repos/Husnexa/Phone-Ustad-Android/releases/latest"}\"")
        // Up to 0.10 the project was called Phone-Ustad.
        buildConfigField("String", "UPDATE_FILES", "\"${server ?: "https://github.com/Husnexa/Phone-Ustad-Android/releases/download/ https://github.com/Husnexa/Phone-Ustad/releases/download/"}\"")
        manifestPlaceholders["plainHttp"] = (server != null).toString()
    }
    // The release key is kept outside the project. Without it, a release build comes out unsigned.
    val keyFolder = File(System.getProperty("user.home"), "Awaz-Guide-Key")
    val keyInfo = File(keyFolder, "key.properties")
    if (keyInfo.exists()) {
        val k = Properties().apply { keyInfo.inputStream().use { load(it) } }
        signingConfigs.create("release") {
            storeFile = File(keyFolder, k.getProperty("file"))
            storePassword = k.getProperty("password")
            keyAlias = k.getProperty("alias")
            keyPassword = k.getProperty("password")
        }
        buildTypes.getByName("release").signingConfig = signingConfigs.getByName("release")
    }
    buildFeatures { buildConfig = true }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}
kotlin { compilerOptions { jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17) } }
dependencies {
    testImplementation("junit:junit:4.13.2")
}
