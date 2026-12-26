plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

android {
    namespace = "com.hogar.guardian"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.hogar.guardian"
        minSdk = 24
        targetSdk = 35
        versionCode = 2
        versionName = "1.1"
    }

    /*
     * Firma estable.
     *
     * Sin esto, cada compilacion en la nube inventa una clave de depuracion
     * distinta y Android rechaza la actualizacion ("signatures do not match"),
     * obligando a desinstalar, lo que con el modo dueño y una cuenta de Google
     * en la tablet es un lio enorme. Con una clave fija, las siguientes
     * versiones se instalan encima sin tocar nada.
     *
     * El .p12 no esta en el repositorio (es publico): lo pone el workflow a
     * partir de un secreto cifrado de GitHub. Si no esta, se compila con la
     * clave de depuracion de siempre y todo sigue funcionando.
     */
    signingConfigs {
        create("fija") {
            val almacen = file("firma.p12")
            if (almacen.exists()) {
                storeFile = almacen
                storeType = "PKCS12"
                storePassword = System.getenv("FIRMA_PASS") ?: ""
                keyAlias = "guardian"
                keyPassword = System.getenv("FIRMA_PASS") ?: ""
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
        }
        debug {
            isMinifyEnabled = false
            if (file("firma.p12").exists()) {
                signingConfig = signingConfigs.getByName("fija")
            }
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
        isCoreLibraryDesugaringEnabled = true
    }

    kotlinOptions {
        jvmTarget = "17"
    }

    buildFeatures {
        viewBinding = true
    }
}

dependencies {
    implementation("androidx.core:core-ktx:1.13.1")
    implementation("androidx.appcompat:appcompat:1.7.0")
    implementation("com.google.android.material:material:1.12.0")
    implementation("androidx.constraintlayout:constraintlayout:2.1.4")
    implementation("androidx.lifecycle:lifecycle-runtime-ktx:2.8.7")
    implementation("androidx.work:work-runtime-ktx:2.9.1")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.9.0")

    // Firebase: el BoM fija versiones compatibles entre si.
    // Sin el plugin google-services: la configuracion se escribe en la tablet,
    // asi el APK no lleva nada de tu proyecto y se puede compilar en la nube.
    implementation(platform("com.google.firebase:firebase-bom:33.7.0"))
    implementation("com.google.firebase:firebase-database-ktx")
    implementation("com.google.firebase:firebase-auth-ktx")

    coreLibraryDesugaring("com.android.tools:desugar_jdk_libs:2.1.3")
}
