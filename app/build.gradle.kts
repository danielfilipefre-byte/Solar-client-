plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
}

android {
    namespace = "com.solarclient.launcher"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.solarclient.launcher"
        minSdk = 26
        targetSdk = 35
        versionCode = 4
        versionName = "0.4.0-alpha"

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"

        // Foco em dispositivos modernos 64-bit (incluindo Redmi Note 14 4G - Snapdragon 685)
        // mantendo x86_64 para emuladores de teste
        ndk {
            abiFilters += listOf("arm64-v8a", "x86_64")
        }

        val microsoftClientId = System.getenv("MICROSOFT_CLIENT_ID") ?: ""
        buildConfigField("String", "MICROSOFT_CLIENT_ID", "\"$microsoftClientId\"")
    }

    // ---------------------------------------------------------------------
    // Assinatura FIXA (Etapa 4A)
    // ---------------------------------------------------------------------
    // O CI gera um keystore efêmero a partir dos GitHub Secrets
    // (SOLAR_KEYSTORE_BASE64 / SOLAR_KEYSTORE_PASSWORD / SOLAR_KEY_ALIAS /
    // SOLAR_KEY_PASSWORD) e o coloca em build/solar-signing/keystore.jks.
    // Nem a chave nem as senhas existem no repositório (.gitignore cobre *.jks).
    //
    // Resultado: builds consecutivos têm o MESMO certificado, então o APK novo
    // instala por cima do antigo (atualização limpa, sem perder instâncias/mundos).
    signingConfigs {
        create("solarFixed") {
            val keyStoreFile = rootProject.file("build/solar-signing/keystore.jks")
            val storePasswordValue = System.getenv("SOLAR_KEYSTORE_PASSWORD") ?: ""
            val keyAliasValue = System.getenv("SOLAR_KEY_ALIAS") ?: ""
            val keyPasswordValue = System.getenv("SOLAR_KEY_PASSWORD") ?: ""
            val usable = keyStoreFile.exists() &&
                storePasswordValue.isNotBlank() &&
                keyAliasValue.isNotBlank() &&
                keyPasswordValue.isNotBlank()
            if (usable) {
                storeFile = keyStoreFile
                storePassword = storePasswordValue
                keyAlias = keyAliasValue
                keyPassword = keyPasswordValue
                enableV1Signing = true
                enableV2Signing = true
                enableV3Signing = true
            }
        }
    }

    buildTypes {
        debug {
            // Sem applicationIdSuffix: o APK de teste precisa instalar por cima
            // de versões anteriores e conversar com o mesmo Keystore/vault.
            versionNameSuffix = "-debug"
            signingConfig = if (signingConfigs.getByName("solarFixed").storeFile != null) {
                signingConfigs.getByName("solarFixed")
            } else {
                signingConfigs.getByName("debug")
            }
        }
        release {
            signingConfig = if (signingConfigs.getByName("solarFixed").storeFile != null) {
                signingConfigs.getByName("solarFixed")
            } else {
                signingConfigs.getByName("debug")
            }
            isMinifyEnabled = true
            isShrinkResources = true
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

    buildFeatures {
        compose = true
        buildConfig = true
    }

    packaging {
        resources {
            excludes += "/META-INF/{AL2.0,LGPL2.1}"
            excludes += "/META-INF/versions/9/OSGI-INF/MANIFEST.MF"
            excludes += "/META-INF/*.kotlin_module"
        }
    }

    lint {
        abortOnError = true
        disable += "GradleDependency"
        disable += "AndroidGradlePluginVersion"
        checkReleaseBuilds = false
    }
}

base {
    archivesName.set("solar-client")
}

dependencies {
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.activity.compose)

    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.ui)
    implementation(libs.androidx.ui.graphics)
    implementation(libs.androidx.ui.tooling.preview)
    implementation(libs.androidx.material3)
    implementation(libs.androidx.material.icons.extended)
    implementation(libs.kotlinx.coroutines.android)
    implementation(libs.commons.compress)
    implementation(libs.xz)

    debugImplementation(libs.androidx.ui.tooling)
    testImplementation(libs.junit)
    testImplementation(libs.kotlinx.coroutines.test)
    testImplementation(libs.org.json)
}
