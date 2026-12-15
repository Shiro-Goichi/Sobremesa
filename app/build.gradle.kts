plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

android {
    namespace = "com.sobremesa.juegos"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.sobremesa.juegos"
        minSdk = 26
        targetSdk = 35
        versionCode = 13
        // Versiones de prueba con 3 números; las oficiales con 2 (1.0, 1.1)
        versionName = "0.5.3"
        // Actualizaciones desde GitHub: solo la versión de prueba las tiene (ver "prueba" abajo)
        buildConfigField("String", "REPO_ACTUALIZACIONES", "\"\"")
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
        }
        // Para probar en el teléfono: igual de rápida que la final, firmada con la llave de depuración
        create("prueba") {
            initWith(getByName("release"))
            signingConfig = signingConfigs.getByName("debug")
            matchingFallbacks += listOf("release")
            buildConfigField("String", "REPO_ACTUALIZACIONES", "\"${findProperty("actualizaciones.repo") ?: ""}\"")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }
    buildFeatures {
        compose = true
        buildConfig = true
    }
}

dependencies {
    implementation("androidx.core:core-ktx:1.15.0")
    implementation("androidx.activity:activity-compose:1.9.3")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.8.7")
    implementation(platform("androidx.compose:compose-bom:2024.12.01"))
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.material3:material3")
    testImplementation("junit:junit:4.13.2")
}
