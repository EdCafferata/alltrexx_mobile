plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.plugin.compose")
}

android {
    namespace = "info.cafferata.alltrexx"
    compileSdk = 36

    defaultConfig {
        applicationId = "info.cafferata.alltrexx"
        minSdk = 26
        targetSdk = 36
        versionCode = 1
        versionName = "1.0.1"
    }

    signingConfigs {
        create("release") {
            if (project.hasProperty("ALLTREXX_STORE_FILE")) {
                storeFile = file(project.findProperty("ALLTREXX_STORE_FILE") as String)
                storePassword = project.findProperty("ALLTREXX_STORE_PASSWORD") as String
                keyAlias = project.findProperty("ALLTREXX_KEY_ALIAS") as String
                keyPassword = project.findProperty("ALLTREXX_KEY_PASSWORD") as String
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            if (project.hasProperty("ALLTREXX_STORE_FILE")) {
                signingConfig = signingConfigs.getByName("release")
            }
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    buildFeatures {
        compose = true
    }
}

dependencies {
    implementation(platform("androidx.compose:compose-bom:2026.06.00"))
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-graphics")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-extended")
    implementation("androidx.activity:activity-compose:1.11.0")
    implementation("androidx.lifecycle:lifecycle-runtime-ktx:2.10.0")
    implementation("androidx.core:core-ktx:1.17.0")

    // Kaarten zonder Google-sleutel (OSM, OpenTopoMap, CyclOSM, OpenSeaMap, ... — gelijk aan iOS).
    implementation("org.osmdroid:osmdroid-android:6.1.20")
    // Fooien (verbruiksartikelen) via Google Play.
    implementation("com.android.billingclient:billing-ktx:8.0.0")

    // Play Billing trekt via com.google.android.gms:play-services-base het oude
    // androidx.fragment 1.0.0/1.1.0 mee, dat Play Console als verouderde SDK meldt.
    // Gradle kiest de hoogste versie, dus deze regel laat de app fragment 1.9.0 bundelen.
    // De app is Compose (+ WebView) en gebruikt zelf geen fragments.
    implementation("androidx.fragment:fragment:1.9.0")

    testImplementation("junit:junit:4.13.2")
    debugImplementation("androidx.compose.ui:ui-tooling")
}
