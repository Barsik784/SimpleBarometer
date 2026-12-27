import java.util.Properties

val appConfig = Properties().apply {
    rootProject.file("app-config.properties").inputStream().use { load(it) }
    rootProject.file("version.properties").inputStream().use { load(it) }
}

fun configString(key: String) =
    appConfig.getProperty(key)
        ?: error("Missing configuration: $key")

fun configInt(key: String) =
    configString(key).toInt()

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

android {
    namespace = configString("APP_ID")
    compileSdk = configInt("COMPILE_SDK")

    defaultConfig {
        applicationId = configString("APP_ID")

        minSdk = configInt("MIN_SDK")
        targetSdk = configInt("TARGET_SDK")

        versionCode = configInt("VERSION_CODE")
        versionName = configString("VERSION_NAME")

        resValue("string", "app_name", configString("APP_NAME"))
    }

    buildTypes {
        release {
            isMinifyEnabled = false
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
    
}
