plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

val opensslRoot = providers.gradleProperty("opensslRootDir")
    .orElse("${rootProject.projectDir}/../openssl-arm64")
    .get()

android {
    namespace = "org.bitcoinfaucet.wallet"
    compileSdk = 35

    defaultConfig {
        applicationId = "org.bitcoinnetwork.wallet"
        buildConfigField("String", "FIREBASE_API_KEY", "\"${providers.gradleProperty("btcnFirebaseApiKey").orElse("").get()}\"")
        buildConfigField("String", "FIREBASE_APP_ID", "\"${providers.gradleProperty("btcnFirebaseAppId").orElse("").get()}\"")
        buildConfigField("String", "FIREBASE_PROJECT_ID", "\"${providers.gradleProperty("btcnFirebaseProjectId").orElse("").get()}\"")
        buildConfigField("String", "FIREBASE_DATABASE_URL", "\"${providers.gradleProperty("btcnFirebaseDatabaseUrl").orElse("").get()}\"")
        minSdk = 26
        targetSdk = 35
        versionCode = 1
        versionName = "0.1.0"

        ndk {
            abiFilters += listOf("arm64-v8a")
        }

        externalNativeBuild {
            cmake {
                arguments += listOf("-DOPENSSL_ROOT_DIR=$opensslRoot")
                cppFlags += listOf("-std=c++17")
            }
        }
    }

    buildFeatures {
        buildConfig = true
    }

    buildTypes {
        release {
            isMinifyEnabled = false
        }
    }

    externalNativeBuild {
        cmake {
            path = file("src/main/cpp/CMakeLists.txt")
            version = "3.22.1"
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions {
        jvmTarget = "17"
    }
}

dependencies {
    implementation(platform("com.google.firebase:firebase-bom:33.7.0"))
    implementation("com.google.firebase:firebase-auth")
    implementation("com.google.firebase:firebase-database")
}
