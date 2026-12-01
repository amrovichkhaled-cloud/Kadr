import java.util.Base64

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

// مفتاح debug ثابت للريبو: ملف debug.keystore.b64 (نص) بيتفك وقت البناء لمفتاح توقيع واحد ثابت،
// فكل بناء يتوقّع بنفس المفتاح والتحديثات تركب فوق القديمة من غير مسح.
// (مفتاح debug مش سر — كلمة السر android معروفة للجميع أصلاً.)
val debugKeystoreFile = layout.projectDirectory.file("debug.keystore").asFile
if (!debugKeystoreFile.exists()) {
    val b64File = layout.projectDirectory.file("debug.keystore.b64").asFile
    if (b64File.exists()) {
        debugKeystoreFile.writeBytes(Base64.getDecoder().decode(b64File.readText().trim()))
    }
}
val useFixedDebugKey = debugKeystoreFile.exists()

android {
    namespace = "app.kadr"
    compileSdk = 34

    defaultConfig {
        applicationId = "app.kadr"
        minSdk = 29          // MediaStore بدون إذن تخزين + أيقونة متكيفة
        targetSdk = 34
        versionCode = 8
        versionName = "0.7.1"
    }

    if (useFixedDebugKey) {
        signingConfigs {
            getByName("debug") {
                storeFile = debugKeystoreFile
                storePassword = "android"
                keyAlias = "kadr-debug"
                keyPassword = "android"
                storeType = "PKCS12"
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }
    buildFeatures { compose = true }
}

dependencies {
    val composeBom = platform("androidx.compose:compose-bom:2024.09.03")
    implementation(composeBom)
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-graphics")
    implementation("androidx.compose.ui:ui-tooling-preview")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-extended")
    debugImplementation("androidx.compose.ui:ui-tooling")

    implementation("androidx.core:core-ktx:1.13.1")
    implementation("androidx.activity:activity-compose:1.9.2")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.8.6")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.8.6")

    val camerax = "1.3.4"
    implementation("androidx.camera:camera-core:$camerax")
    implementation("androidx.camera:camera-camera2:$camerax")
    implementation("androidx.camera:camera-lifecycle:$camerax")
    implementation("androidx.camera:camera-view:$camerax")
    implementation("androidx.camera:camera-extensions:$camerax")
    implementation("androidx.camera:camera-video:$camerax")
    implementation("androidx.exifinterface:exifinterface:1.3.7")

    implementation("com.google.mlkit:face-detection:16.1.7")
}
