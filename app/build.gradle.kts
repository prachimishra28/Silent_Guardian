plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("com.google.gms.google-services")
}

android {
    namespace = "com.example.silentguardian.app"
    compileSdk = 35   // ✅ Updated

    defaultConfig {
        applicationId = "com.example.silentguardian.app"
        minSdk = 23
        targetSdk = 35  // ✅ Updated
        versionCode = 1
        versionName = "1.0"
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions {
        jvmTarget = "17"
    }
    
    // Add test source sets configuration
    testOptions {
        unitTests {
            isIncludeAndroidResources = true
        }
    }
}

// Create a testClasses task alias for compatibility
tasks.register("testClasses") {
    dependsOn("compileDebugUnitTestSources")
    description = "Compiles test classes (alias for compileDebugUnitTestSources)"
    group = "verification"
}

dependencies {
    implementation("androidx.appcompat:appcompat:1.7.1")
    implementation("com.google.android.material:material:1.12.0")
    implementation("androidx.activity:activity-ktx:1.10.1")
    implementation("androidx.constraintlayout:constraintlayout:2.2.1")

    // Firebase
    implementation(platform("com.google.firebase:firebase-bom:33.4.0"))
    implementation("com.google.firebase:firebase-auth")
    implementation("com.google.firebase:firebase-database")
    implementation("com.google.firebase:firebase-firestore")
    implementation("com.google.firebase:firebase-messaging")
    implementation("com.google.firebase:firebase-storage")

    // Google Play Services for Location and Geofencing
    implementation("com.google.android.gms:play-services-location:21.0.1")
    implementation("com.google.android.gms:play-services-maps:18.2.0")
    implementation("com.google.android.gms:play-services-awareness:19.0.1")
    implementation("com.google.android.material:material:1.11.0")
    
    // WorkManager for background tasks
    implementation("androidx.work:work-runtime:2.9.0")
    
    // Sensor and Accelerometer
    implementation("androidx.core:core-ktx:1.12.0")
    
    // Network and Connectivity
    implementation("androidx.lifecycle:lifecycle-service:2.7.0")
    
    // Additional UI components
    implementation("androidx.recyclerview:recyclerview:1.3.2")
    implementation("androidx.cardview:cardview:1.0.0")

    testImplementation("junit:junit:4.13.2")
    androidTestImplementation("androidx.test.ext:junit:1.3.0")
    androidTestImplementation("androidx.test.espresso:espresso-core:3.7.0")
}
