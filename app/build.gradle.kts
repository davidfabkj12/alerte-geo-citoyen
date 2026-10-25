import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
}

// Config réseau par machine, lue dans local.properties (non commité).
// Ex. pour un téléphone physique : apiHost=192.168.1.42 (et au besoin apiPort=3000).
// Sans rien : défauts adaptés à l'émulateur (10.0.2.2).
val localProps = Properties().apply {
    val f = rootProject.file("local.properties")
    if (f.exists()) f.inputStream().use { load(it) }
}
fun backendProp(key: String, default: String): String =
    localProps.getProperty(key)?.takeIf { it.isNotBlank() } ?: default

android {
    namespace = "com.lushi.citoyenne"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.lushi.citoyenne"
        minSdk = 24
        targetSdk = 35
        versionCode = 1
        versionName = "1.0"

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        vectorDrawables {
            useSupportLibrary = true
        }

        // Hôte + port REST du backend (le broker MQTT a sa propre config plus bas).
        // Défaut émulateur 10.0.2.2 ; surchargeable via apiHost/apiPort dans local.properties.
        buildConfigField("String", "API_HOST", "\"${backendProp("apiHost", "10.0.2.2")}\"")
        buildConfigField("String", "API_PORT", "\"${backendProp("apiPort", "3000")}\"")

        // Broker MQTT : LOCAL (Mosquitto, défaut = même hôte que l'API, 1883, clair)
        // ou ONLINE (HiveMQ Cloud : mqttTls=true, mqttPort=8883, mqttHost/mqttUser/mqttPass).
        // Tout est dans local.properties (non commité) — aucun secret en dur.
        buildConfigField("String",  "MQTT_HOST", "\"${backendProp("mqttHost", backendProp("apiHost", "10.0.2.2"))}\"")
        buildConfigField("String",  "MQTT_PORT", "\"${backendProp("mqttPort", "1883")}\"")
        buildConfigField("boolean", "MQTT_TLS",  backendProp("mqttTls", "false"))
        buildConfigField("String",  "MQTT_USER", "\"${backendProp("mqttUser", "")}\"")
        buildConfigField("String",  "MQTT_PASS", "\"${backendProp("mqttPass", "")}\"")
    }

    buildTypes {
        debug {
            // Poste de dev : Gitea occupe le 3000, le backend Docker est exposé sur 3005.
            // apiHost/apiPort de local.properties l'emportent (ex. test sur téléphone physique).
            buildConfigField("String", "API_HOST", "\"${backendProp("apiHost", "10.0.2.2")}\"")
            buildConfigField("String", "API_PORT", "\"${backendProp("apiPort", "3005")}\"")
        }
        release {
            isMinifyEnabled = false
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_11
        targetCompatibility = JavaVersion.VERSION_11
    }
    buildFeatures {
        viewBinding = true
        buildConfig = true
    }
    testOptions {
        // Tests JVM : les appels au SDK Android non simulés (ex. android.util.Log)
        // renvoient une valeur par défaut au lieu de lever « Method not mocked ».
        unitTests.isReturnDefaultValues = true
    }
}
dependencies {
    // Android core
    implementation("androidx.core:core-ktx:1.13.1")
    implementation("androidx.core:core-splashscreen:1.0.1")
    implementation("androidx.appcompat:appcompat:1.7.0")
    implementation("com.google.android.material:material:1.12.0")
    implementation("androidx.constraintlayout:constraintlayout:2.1.4")
    implementation("androidx.lifecycle:lifecycle-viewmodel-ktx:2.8.4")
    implementation("androidx.lifecycle:lifecycle-runtime-ktx:2.8.4")
    implementation("androidx.activity:activity-ktx:1.9.1")

    // Navigation
    implementation("androidx.navigation:navigation-fragment-ktx:2.7.7")
    implementation("androidx.navigation:navigation-ui-ktx:2.7.7")
    implementation("com.google.android.gms:play-services-location:21.3.0")

    // Listes
    implementation("androidx.recyclerview:recyclerview:1.3.2")

    // Carte — osmdroid
    implementation("org.osmdroid:osmdroid-android:6.1.18")

    // Réseau REST
    implementation("com.squareup.retrofit2:retrofit:2.11.0")
    implementation("com.squareup.retrofit2:converter-gson:2.11.0")
    implementation("com.squareup.okhttp3:logging-interceptor:4.12.0")

    // MQTT (client Paho pur ; pas paho.android.service, qui plante sur Android 12+)
    implementation("org.eclipse.paho:org.eclipse.paho.client.mqttv3:1.2.5")

    // Stockage token
    implementation("androidx.security:security-crypto:1.1.0-alpha06")

    // Coroutines
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.8.1")

    // Tests
    testImplementation("junit:junit:4.13.2")
    testImplementation("org.jetbrains.kotlinx:kotlinx-coroutines-test:1.8.1")
    testImplementation("io.mockk:mockk:1.13.13")
    testImplementation("androidx.arch.core:core-testing:2.2.0")
    androidTestImplementation("androidx.test.ext:junit:1.2.1")
    androidTestImplementation("androidx.test:core:1.6.1")
    androidTestImplementation("androidx.test:rules:1.6.1")
    androidTestImplementation("androidx.test:runner:1.6.2")
    // NB : pas d'Espresso — son injection d'événements est incompatible avec l'API 37
    // de l'émulateur (NoSuchMethodException InputManager.getInstance). On pilote l'UI
    // via ActivityScenario.onActivity + waitForIdleSync à la place.
}