plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

android {
    namespace = "com.sami.airo"
    compileSdk = 34
    defaultConfig {
        applicationId = "com.sami.airo"
        minSdk = 26
        targetSdk = 34
        versionCode = System.getenv("GITHUB_RUN_NUMBER")?.toInt() ?: 1
        versionName = "0.2"
    }
    signingConfigs {
        getByName("debug") {
            val fixed = rootProject.file("signing/airo.keystore")
            if (fixed.exists()) {
                storeFile = fixed
                storePassword = "android"
                keyAlias = "airo"
                keyPassword = "android"
            }
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }
    androidResources { noCompress += "task" }
}

dependencies {
    val camerax = "1.3.4"
    implementation("androidx.camera:camera-camera2:$camerax")
    implementation("androidx.camera:camera-lifecycle:$camerax")
    implementation("androidx.lifecycle:lifecycle-service:2.8.4")
    implementation("androidx.core:core-ktx:1.13.1")
    implementation("com.google.mediapipe:tasks-vision:0.10.14")
}

// ينزّل نموذج التعرف على اليد أول مرة
val downloadModel by tasks.registering {
    doLast {
        listOf("hand_landmarker", "face_landmarker").forEach { name ->
            val target = file("src/main/assets/$name.task")
            if (!target.exists()) {
                target.parentFile.mkdirs()
                val temp = file("src/main/assets/$name.part")
                uri("https://storage.googleapis.com/mediapipe-models/$name/$name/float16/1/$name.task")
                    .toURL().openStream().use { input -> temp.outputStream().use { input.copyTo(it) } }
                temp.renameTo(target)
            }
        }
    }
}
tasks.named("preBuild") { dependsOn(downloadModel) }
