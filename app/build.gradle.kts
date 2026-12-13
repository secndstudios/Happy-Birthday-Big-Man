import java.util.Properties

plugins {
    id("com.android.application")
}

// Clave de firma: fuera del repositorio (C:/dev/studio-firma). Nunca se sube a GitHub.
val signing = Properties().apply {
    val f = file("../../studio-firma/keystore.properties")
    if (f.exists()) f.inputStream().use { load(it) }
}

android {
    namespace = "com.imanol.studio"
    compileSdk = 37

    defaultConfig {
        applicationId = "com.imanol.studio"
        minSdk = 26
        targetSdk = 37
        versionCode = 1
        versionName = "1.0"
    }

    signingConfigs {
        if (signing.getProperty("storeFile") != null) create("release") {
            storeFile = file(signing.getProperty("storeFile"))
            storePassword = signing.getProperty("storePassword")
            keyAlias = signing.getProperty("keyAlias")
            keyPassword = signing.getProperty("keyPassword")
        }
    }

    buildTypes {
        release {
            signingConfigs.findByName("release")?.let { signingConfig = it }
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
        }
    }

    androidResources {
        // La app solo está en español: fuera las traducciones de las librerías.
        localeFilters += listOf("es")
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    packaging {
        resources.excludes += listOf("META-INF/*.version", "META-INF/**/*.kotlin_builtins", "kotlin/**", "DebugProbesKt.bin")
    }

    testOptions {
        unitTests.isReturnDefaultValues = true
    }
}

dependencies {
    implementation("androidx.recyclerview:recyclerview:1.4.0")
    // Solo para los avisos (sección 9 del encargo).
    implementation("androidx.work:work-runtime:2.11.2")

    testImplementation("junit:junit:4.13.2")
    // El org.json de Android no funciona en los tests de JVM: usamos el real.
    testImplementation("org.json:json:20260814")
}
