plugins {
id("com.android.application")
}

android {
    namespace = "com.kassem.skymanv2"
    compileSdk = 33

    // 1. أضف هذا الجزء الخاص بإعدادات التوقيع
    signingConfigs {
        create("release") {
            // تأكد أن ملف kassem-key.jks موجود داخل مجلد app
            storeFile = file("kassem-key.jks") 
            storePassword = "738732700A&t"
            keyAlias = "kassem_alias"
            keyPassword = "738732700A&t"
        }
    }

    defaultConfig {  
        applicationId = "com.kassem.KasManST7"  
        minSdk = 26
        targetSdk = 33  
        versionCode = 1  
        versionName = "1.0"  

        vectorDrawables {  
            useSupportLibrary = true  
        }  
    }  

    compileOptions {  
        sourceCompatibility = JavaVersion.VERSION_11  
        targetCompatibility = JavaVersion.VERSION_11  
    }  

    buildTypes {  
        release {  
            // 2. ربط التوقيع بنسخة الـ release
            signingConfig = signingConfigs.getByName("release")
            
            isMinifyEnabled = true  
            proguardFiles(  
                getDefaultProguardFile("proguard-android-optimize.txt"),  
                "proguard-rules.pro"  
            )  
        }  
    }  

    buildFeatures {  
        viewBinding = true
        dataBinding = true
    }  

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

dependencies {
implementation("androidx.cardview:cardview:1.0.0")
implementation("androidx.recyclerview:recyclerview:1.2.1")
implementation("androidx.swiperefreshlayout:swiperefreshlayout:1.1.0")
implementation("androidx.constraintlayout:constraintlayout:2.1.4")
implementation("androidx.appcompat:appcompat:1.6.1")
implementation("com.google.android.material:material:1.9.0")
implementation("com.github.PhilJay:MPAndroidChart:v3.1.0")

// مكتبة Mikrotik من ملف JAR محلي  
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