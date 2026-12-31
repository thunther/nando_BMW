plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
}

// ── Versión ────────────────────────────────────────────────────────────────
// En GitHub Actions la versión sale de la etiqueta (v1.2.3 → 1.2.3).
// En local se usa la última etiqueta de git (o 0.1.0 si no hay)
// Sin -PappVersionName (compilación en Android Studio) se usa la última etiqueta de git,
// para que el versionCode local nunca repita uno ya subido a Google Play.
val gitTagVersion: String? = try {
    providers.exec {
        commandLine("git", "describe", "--tags", "--abbrev=0")
        isIgnoreExitValue = true
    }.standardOutput.asText.get().trim().removePrefix("v").ifEmpty { null }
} catch (e: Exception) { null }
val appVersionName: String = providers.gradleProperty("appVersionName").orNull ?: gitTagVersion ?: "0.1.0"
val appVersionCode: Int = appVersionName.split(".").map { it.filter(Char::isDigit).toIntOrNull() ?: 0 }
    .let { p -> (p.getOrElse(0) { 0 } * 10000) + (p.getOrElse(1) { 0 } * 100) + p.getOrElse(2) { 0 } }
    .coerceAtLeast(1)

// ── Secretos (variables de entorno en CI; vacíos en local) ─────────────────
fun env(name: String): String = System.getenv(name) ?: ""
fun quoted(s: String) = "\"" + s.replace("\\", "\\\\").replace("\"", "\\\"") + "\""

val githubRepo = env("GITHUB_REPOSITORY").ifEmpty { "TU_USUARIO/nando_BMW" }

android {
    namespace = "com.nando.bmw"
    compileSdk {
        version = release(37)
    }

    defaultConfig {
        applicationId = "com.nando.bmw"
        minSdk = 24
        targetSdk = 37
        versionCode = appVersionCode
        versionName = appVersionName

        buildConfigField("String", "GITHUB_REPO", quoted(githubRepo))
        // La clave de Aptabase no es secreta (va dentro de cualquier APK); el secreto APTABASE_KEY la sustituye si existe
        buildConfigField("String", "APTABASE_KEY", quoted(env("APTABASE_KEY").ifEmpty { "A-EU-5703448236" }))
        buildConfigField("String", "STATS_URL", quoted(env("STATS_URL")))
        buildConfigField("String", "STATS_TOKEN", quoted(env("STATS_TOKEN")))

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    signingConfigs {
        // GitHub: keystore propio de nando_BMW (secretos KEYSTORE_*)
        val ksPath = env("KEYSTORE_PATH")
        if (ksPath.isNotEmpty() && file(ksPath).exists()) {
            create("release") {
                storeFile = file(ksPath)
                storePassword = env("KEYSTORE_PASSWORD")
                keyAlias = env("KEY_ALIAS")
                keyPassword = env("KEY_PASSWORD")
            }
        }
        // Google Play: clave de subida compartida con tus otras apps (secretos PLAY_KEYSTORE_*)
        val playPath = env("PLAY_KEYSTORE_PATH")
        if (playPath.isNotEmpty() && file(playPath).exists()) {
            create("play") {
                storeFile = file(playPath)
                storePassword = env("PLAY_KEYSTORE_PASSWORD")
                keyAlias = env("PLAY_KEY_ALIAS")
                keyPassword = env("PLAY_KEY_PASSWORD")
            }
        }
    }

    // Dos canales de distribución:
    //  - github: APK con autoactualización desde GitHub Releases
    //  - play:   AAB para Google Play (Play no permite que la app se actualice sola
    //            ni el permiso REQUEST_INSTALL_PACKAGES)
    flavorDimensions += "canal"
    productFlavors {
        create("github") {
            dimension = "canal"
            buildConfigField("boolean", "SELF_UPDATE", "true")
            buildConfigField("String", "BRAND", "\"_BMW\"")
            signingConfig = signingConfigs.findByName("release") ?: signingConfigs.getByName("debug")
        }
        create("play") {
            dimension = "canal"
            // Paquete propio en Play: sin la marca y sin chocar con la versión de GitHub
            applicationId = "com.nando.motodiag"
            buildConfigField("boolean", "SELF_UPDATE", "false")
            // Google Play no admite marcas ajenas en el nombre: allí la app es "nando_Moto Diag"
            buildConfigField("String", "BRAND", "\"_Moto\"")
            signingConfig = signingConfigs.findByName("play") ?: signingConfigs.findByName("release") ?: signingConfigs.getByName("debug")
        }
    }

    buildTypes {
        release {
            // R8 desactivado: con "packageScope" (de la plantilla) rompía el arranque
            // (IllegalAccessError en kotlin.collections). El APK queda algo más grande, sin más efecto.
            optimization {
                enable = false
            }
            // La firma la pone cada canal (productFlavors)
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_11
        targetCompatibility = JavaVersion.VERSION_11
    }
    buildFeatures {
        compose = true
        buildConfig = true
    }
}

dependencies {
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.graphics)
    implementation(libs.androidx.compose.ui.tooling.preview)
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    testImplementation(libs.junit)
    androidTestImplementation(platform(libs.androidx.compose.bom))
    androidTestImplementation(libs.androidx.compose.ui.test.junit4)
    androidTestImplementation(libs.androidx.espresso.core)
    androidTestImplementation(libs.androidx.junit)
    debugImplementation(libs.androidx.compose.ui.test.manifest)
    debugImplementation(libs.androidx.compose.ui.tooling)
}
