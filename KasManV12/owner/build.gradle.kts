import java.util.Properties

plugins {
    id("com.android.application")
}

val keys = Properties().apply {
    val f = rootProject.file("secrets/keystore.properties")
    if (f.exists()) f.inputStream().use { load(it) }
}

// تطبيق المالك وحده: يصدر أكواد التفعيل. لا يُرسل لأحد.
android {
    namespace = "com.kassem.owner"
    compileSdk = 34
    signingConfigs {
        create("release") {
            storeFile = rootProject.file("secrets/kasman-release.jks")
            storePassword = keys.getProperty("storePassword")
            keyAlias = keys.getProperty("keyAlias")
            keyPassword = keys.getProperty("storePassword")
        }
    }
    sourceSets.getByName("main").java.srcDir("../shared/java")
    defaultConfig {
        applicationId = "com.kassem.kasmanpro.owner"
        minSdk = 26
        targetSdk = 33
        versionCode = 4
        versionName = "1.3"
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_11
        targetCompatibility = JavaVersion.VERSION_11
    }
    buildTypes {
        release {
            if (keys.isNotEmpty()) signingConfig = signingConfigs.getByName("release")
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"))
        }
    }
}

dependencies {
    implementation(platform("com.google.firebase:firebase-bom:35.3.0"))
    implementation("com.google.firebase:firebase-auth")
    implementation("com.google.firebase:firebase-firestore")
}
