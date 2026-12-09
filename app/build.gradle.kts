plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

android {
    namespace = "com.lig7o.coupangrate"
    compileSdk = 36

    defaultConfig {
        applicationId = "com.lig7o.coupangrate"
        minSdk = 26
        targetSdk = 36
        // 저장소를 새로 만들어 실행 번호가 1부터 다시 시작했다(2026-12-08). 덮어 설치가 되도록
        // 예전 마지막 버전(17)보다 크게 100을 더한다.
        val build = (System.getenv("GITHUB_RUN_NUMBER")?.toIntOrNull() ?: 0) + 100
        versionCode = build
        versionName = "1.11.$build"
    }

    // 공개 저장소에 둔 고정 키(비밀 아님). 매번 같은 키로 서명해야 새 버전을 덮어 설치할 수 있다.
    signingConfigs {
        create("fixed") {
            storeFile = rootProject.file("keystore/debug.p12")
            storeType = "pkcs12"
            storePassword = "android"
            keyAlias = "coupangrate"
            keyPassword = "android"
        }
    }

    buildTypes {
        debug {
            signingConfig = signingConfigs.getByName("fixed")
        }
        release {
            isMinifyEnabled = false
            signingConfig = signingConfigs.getByName("fixed")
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
    implementation("androidx.core:core-ktx:1.13.1")
    testImplementation("junit:junit:4.13.2")
    testImplementation("org.jetbrains.kotlin:kotlin-test-junit:2.1.21")
}
