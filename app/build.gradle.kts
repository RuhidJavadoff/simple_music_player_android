// Top-level plugins bloku adətən artıq mövcuddur
plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("kotlin-kapt")
    id("kotlin-parcelize")
}

android {
    namespace = "com.ruhidjavadoff.sadmusiqialar" // Paket adınızın doğruluğunu yoxlayın
    compileSdk = 35 // Hədəf SDK versiyanız

    defaultConfig {
        applicationId = "com.ruhidjavadoff.sadmusiqialar"
        minSdk = 23 // Başlanğıcda təyin etdiyimiz minimum SDK
        targetSdk = 35 // Hədəf SDK versiyanız
        versionCode = 20
        versionName = "Alfa 5.55.2206"

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        vectorDrawables {
            useSupportLibrary = true
        }

        // RenderScript üçün əlavələr (əgər xüsusi RenderScript transformasiyası istifadə etsəniz)
        renderscriptTargetApi = 30
        renderscriptSupportModeEnabled = true
    }

    buildTypes {
        release {
            isMinifyEnabled = false // ProGuard-ı aktivləşdirmək istəyirsinizsə true edin
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_11 // Java 11 olaraq təyin edildi
        targetCompatibility = JavaVersion.VERSION_11 // Java 11 olaraq təyin edildi
    }
    kotlinOptions {
        jvmTarget = "11" // Kotlin JVM hədəfi "11" olaraq təyin edildi
    }

    buildFeatures {
        dataBinding = true
        viewBinding = true
        // renderscript = true // Adətən defaultConfig-dəki kifayətdir
    }

    packaging {
        resources {
            excludes += "/META-INF/{AL2.0,LGPL2.1}"
        }
    }
    sourceSets {
        getByName("main") {
            assets {
                srcDirs("src\\main\\assets", "src\\main\\assets")
            }
        }
    }
}

dependencies {
    // Glide
    implementation("com.github.bumptech.glide:glide:4.16.0")
    kapt("com.github.bumptech.glide:compiler:4.16.0")

    // Glide Transformations (Wasabeef) - ARTIQ LAZIM DEYİL
    // implementation("jp.wasabeef:glide-transformations:4.3.0")

    // Coil (PodcastAdapter üçün) - BU SƏTRİN AKTİV OLDUĞUNDAN ƏMİN OLUN
    implementation("io.coil-kt:coil:2.6.0") // Ən son Coil versiyasını yoxlayın

    // Mövcud standart kitabxanalar
    implementation("androidx.core:core-ktx:1.16.0")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-core:1.7.3")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.7.3")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-guava:1.7.3")

    implementation("com.google.android.material:material:1.12.0")
    implementation("androidx.constraintlayout:constraintlayout:2.1.4")
    implementation("androidx.recyclerview:recyclerview:1.3.2")
    implementation("androidx.palette:palette-ktx:1.0.0")

    val appcompatVersion = "1.7.0"
    implementation("androidx.appcompat:appcompat:$appcompatVersion")
    implementation("androidx.appcompat:appcompat-resources:$appcompatVersion")

    implementation("androidx.lifecycle:lifecycle-runtime-ktx:2.7.0")
    implementation("androidx.lifecycle:lifecycle-viewmodel-ktx:2.7.0")
    implementation("androidx.activity:activity-ktx:1.9.0")

    val media3Version = "1.3.1"
    implementation("androidx.media3:media3-exoplayer:$media3Version")
    implementation("androidx.media3:media3-session:$media3Version")
    implementation("androidx.media3:media3-ui:$media3Version")
    implementation("androidx.media3:media3-common:$media3Version")
    implementation("androidx.media:media:1.7.0")

    implementation("androidx.fragment:fragment-ktx:1.8.2")
    implementation("androidx.preference:preference-ktx:1.2.1")

    implementation("com.google.guava:guava:33.3.1-android")

    implementation("androidx.swiperefreshlayout:swiperefreshlayout:1.1.0")

    // Retrofit & OkHttp
    implementation("com.squareup.retrofit2:retrofit:2.9.0")
    implementation("com.squareup.retrofit2:converter-gson:2.9.0")
    implementation("com.squareup.okhttp3:logging-interceptor:4.9.3")
    implementation("com.airbnb.android:lottie:6.3.0")

    // Test kitabxanaları
    testImplementation("junit:junit:4.13.2")
    androidTestImplementation("androidx.test.ext:junit:1.2.1")
    androidTestImplementation("androidx.test.espresso:espresso-core:3.6.1")
}
