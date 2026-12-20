import java.util.Properties

plugins {
    id("com.android.application")
}

// Podpisový klíč pro release se čte z keystore.properties (není v gitu).
// Když soubor chybí, release se podepíše debug klíčem, aby šel build vždycky spustit.
val keystoreProps = Properties().apply {
    val f = rootProject.file("keystore.properties")
    if (f.exists()) f.inputStream().use { load(it) }
}

android {
    namespace = "cz.diktafon"
    compileSdk = 36

    defaultConfig {
        applicationId = "cz.diktafon"
        minSdk = 26
        targetSdk = 36
        versionCode = 5
        versionName = "1.4"
    }

    signingConfigs {
        if (keystoreProps.isNotEmpty()) {
            create("release") {
                storeFile = rootProject.file(keystoreProps.getProperty("storeFile"))
                storePassword = keystoreProps.getProperty("storePassword")
                keyAlias = keystoreProps.getProperty("keyAlias")
                keyPassword = keystoreProps.getProperty("keyPassword")
            }
        }
    }

    buildFeatures {
        buildConfig = true
    }

    // standard: bez služby přístupnosti, Play Protect ho při instalaci ze souboru pustí.
    // full: se službou přístupnosti pro nahrávání hovorů mikrofonem; instalace přes adb.
    flavorDimensions += "edice"
    productFlavors {
        create("standard") {
            dimension = "edice"
            isDefault = true
            buildConfigField("boolean", "CALL_A11Y", "false")
        }
        create("full") {
            dimension = "edice"
            versionNameSuffix = " plná"
            buildConfigField("boolean", "CALL_A11Y", "true")
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            signingConfig = signingConfigs.findByName("release") ?: signingConfigs.getByName("debug")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}
