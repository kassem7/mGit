import java.util.Properties

plugins {
    id("com.android.application")
}

// مفاتيح التوقيع خارج git. بدونها يُبنى تطبيق التجربة فقط.
val keys = Properties().apply {
    val f = rootProject.file("secrets/keystore.properties")
    if (f.exists()) f.inputStream().use { load(it) }
}

val play = project.hasProperty("play")

android {
    namespace = "com.kassem.skymanv2"
    compileSdk = 36

    signingConfigs {
        create("release") {
            storeFile = rootProject.file("secrets/kasman-release.jks")
            storePassword = keys.getProperty("storePassword")
            keyAlias = keys.getProperty("keyAlias")
            keyPassword = keys.getProperty("storePassword")
        }
    }

    // كود مشترك مع تطبيق المالك
    sourceSets.getByName("main").java.srcDir("../shared/java")
    // قواعد الحماية التي ينشرها التطبيق في قاعدة كل مدير
    sourceSets.getByName("main").assets.srcDir("../firebase/net")

    defaultConfig {  
        applicationId = "com.kassem.kasmanpro"  
        minSdk = 26
        targetSdk = 36  
        versionCode = 14
        versionName = "3.6"  

        // نسخة متجر Google Play: ‎-Pplay. الشراء فيها عبر Google Play بدل كود التفعيل
        buildConfigField("boolean", "PLAY", "${play}")

        vectorDrawables {  
            useSupportLibrary = true  
        }  
    }  

    compileOptions {  
        sourceCompatibility = JavaVersion.VERSION_11  
        targetCompatibility = JavaVersion.VERSION_11  
    }  

    buildTypes {
        debug { buildConfigField("String", "CERT", "\"\"") }
        release {  
            if (keys.isNotEmpty()) signingConfig = signingConfigs.getByName("release")
            // بصمة شهادتنا: نسخة يعاد توقيعها بعد التعديل تتوقف عن العمل كمفعّلة
            buildConfigField("String", "CERT", "\"${keys.getProperty("cert", "")}\"")
            
            isMinifyEnabled = true  
            proguardFiles(  
                getDefaultProguardFile("proguard-android-optimize.txt"),  
                "proguard-rules.pro"  
            )  
        }  
    }  

    // ثلاثة تطبيقات من كود واحد، وكلها على قاعدة البيانات نفسها
    flavorDimensions += "role"
    productFlavors {
        create("manager") {
            dimension = "role"
            buildConfigField("String", "ROLE", "\"manager\"")
            manifestPlaceholders["appLabel"] = "@string/app_label"
        }
        create("distributor") {
            dimension = "role"
            applicationIdSuffix = ".distributor"
            buildConfigField("String", "ROLE", "\"distributor\"")
            manifestPlaceholders["appLabel"] = "@string/app_label"
        }
        create("client") {
            dimension = "role"
            applicationIdSuffix = ".client"
            buildConfigField("String", "ROLE", "\"client\"")
            manifestPlaceholders["appLabel"] = "@string/app_label"
        }
    }

    // الشراء عبر Google Play للمدير والموزع في نسخة المتجر فقط. العميل مجاني.
    listOf("manager", "distributor", "client").forEach { f ->
        val buys = play && f != "client"
        sourceSets.getByName(f).java.srcDir(if (buys) "src/play/java" else "src/direct/java")
        productFlavors.getByName(f).buildConfigField("String", "PLAY_KEY", "\"${keys.getProperty("playKey.$f", "")}\"")
    }

    buildFeatures {  
        buildConfig = true
        viewBinding = true
        dataBinding = true
    }  

    // android:tint يعمل في كل الإصدارات من minSdk، وبعض الشاشات لا ترث AppCompat
    lint { disable += "UseAppTint" }

    packagingOptions {  
        resources {  
            excludes += "META-INF/*.kotlin_module"  
            excludes += "stylesheet.css"  
        }  
    }

}

dependencies {
implementation("androidx.cardview:cardview:1.0.0")
implementation("androidx.recyclerview:recyclerview:1.2.1")
implementation("androidx.swiperefreshlayout:swiperefreshlayout:1.1.0")
implementation("androidx.constraintlayout:constraintlayout:2.1.4")
implementation("androidx.appcompat:appcompat:1.6.1")
implementation("com.google.android.material:material:1.9.0")
implementation("com.github.PhilJay:MPAndroidChart:v3.1.0")

// مكتبة Mikrotik من ملف JAR محلي  
// المحاسبة أونلاين/أوفلاين
implementation(platform("com.google.firebase:firebase-bom:35.3.0"))
implementation("com.google.firebase:firebase-auth")
implementation("com.google.firebase:firebase-firestore")
// إذن حساب جوجل لإنشاء قاعدة المدير
implementation("com.google.android.gms:play-services-auth:21.2.0")
if (play) for (f in listOf("manager", "distributor")) add("${f}Implementation", "com.android.billingclient:billing:8.3.0")
testImplementation("junit:junit:4.13.2")

implementation(files("libs/mikrotik-3.0.8-2.jar"))  

// ملفات iText 9.2.0 التنفيذية فقط (بدون Javadoc)  
implementation(files("libs/kernel-9.2.0.jar"))  
implementation(files("libs/layout-9.2.0.jar"))  
implementation(files("libs/io-9.2.0.jar"))  
implementation(files("libs/forms-9.2.0.jar"))  
implementation(files("libs/barcodes-9.2.0.jar"))  
implementation(files("libs/pdfa-9.2.0.jar"))  
implementation(files("libs/pdfua-9.2.0.jar"))  
implementation(files("libs/sign-9.2.0.jar"))  
implementation(files("libs/svg-9.2.0.jar"))  
implementation(files("libs/commons-9.2.0.jar"))  
implementation(files("libs/styled-xml-parser-9.2.0.jar"))  
  
// إضافة SLF4J  
implementation("org.slf4j:slf4j-api:1.7.36")  
implementation("org.slf4j:slf4j-android:1.7.36")  // نسخة Android  


implementation("net.sourceforge.jexcelapi:jxl:2.6.12")
//implementation("com.github.pjfanning:excel-streaming-reader:3.0.0")
//implementation("com.monitorjbl:xlsx-streamer:2.2.0")
    
}
