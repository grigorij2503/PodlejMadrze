import java.util.Properties

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.plugin.compose")
    id("com.google.devtools.ksp")
    id("androidx.room")
}

val localProperties = Properties().apply {
    rootProject.file("local.properties").takeIf { it.isFile }?.reader(Charsets.UTF_8)?.use { load(it) }
}
fun adId(key: String, testId: String, pattern: Regex): String =
    localProperties.getProperty(key)?.trim()?.takeIf { it.matches(pattern) } ?: testId

val adAppId = adId("admob.appId", "ca-app-pub-3940256099942544~3347511713", Regex("ca-app-pub-[0-9]+~[0-9]+"))
val adUnitPattern = Regex("ca-app-pub-[0-9]+/[0-9]+")
val bannerId = adId("admob.bannerId", "ca-app-pub-3940256099942544/9214589741", adUnitPattern)
val rewardedId = adId("admob.rewardedId", "ca-app-pub-3940256099942544/5224354917", adUnitPattern)

android {
    namespace = "pl.pointblank.podlejmadrze"
    compileSdk = 37

    defaultConfig {
        applicationId = "pl.pointblank.podlejmadrze"
        minSdk = 26
        targetSdk = 37
        versionCode = 2
        versionName = "1.1"
        manifestPlaceholders["adMobAppId"] = adAppId
        buildConfigField("String", "ADMOB_BANNER_ID", "\"$bannerId\"")
        buildConfigField("String", "ADMOB_REWARDED_ID", "\"$rewardedId\"")
    }

    buildTypes {
        release {
            optimization {
                enable = true
            }
        }
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }

    androidResources {
        noCompress += "tflite"
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}

room {
    schemaDirectory("$projectDir/schemas")
}

dependencies {
    implementation(platform("androidx.compose:compose-bom:2025.10.01"))
    implementation("androidx.activity:activity-compose:1.11.0")
    implementation("androidx.compose.foundation:foundation")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-core")
    implementation("androidx.compose.ui:ui")
    implementation("androidx.core:core-ktx:1.17.0")
    implementation("androidx.core:core-splashscreen:1.2.0")
    implementation("androidx.datastore:datastore-preferences:1.3.0")
    implementation("androidx.exifinterface:exifinterface:1.4.1")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.9.4")
    implementation("androidx.lifecycle:lifecycle-viewmodel-ktx:2.9.4")
    implementation("androidx.navigation:navigation-compose:2.9.5")
    implementation("androidx.room:room-runtime:2.8.4")
    implementation("androidx.room:room-ktx:2.8.4")
    ksp("androidx.room:room-compiler:2.8.4")
    implementation("androidx.work:work-runtime-ktx:2.11.0")
    implementation("com.google.ai.edge.litert:litert:1.4.2")
    implementation("io.insert-koin:koin-android:4.1.1")
    implementation("io.insert-koin:koin-androidx-compose:4.1.1")
    implementation("com.google.android.gms:play-services-ads:24.9.0")
    implementation("com.android.billingclient:billing:8.1.0")
    testImplementation("junit:junit:4.13.2")
    testImplementation("org.jetbrains.kotlinx:kotlinx-coroutines-test:1.10.2")
}
