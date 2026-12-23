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
    namespace = "cz.bleskovepocty"
    compileSdk = 36

    defaultConfig {
        applicationId = "cz.bleskovepocty"
        minSdk = 24
        targetSdk = 36
        versionCode = 5
        versionName = "2.2.1"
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
