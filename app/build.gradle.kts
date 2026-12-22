import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    id("com.google.gms.google-services") version "4.4.4" apply false
}

if (file("google-services.json").isFile) apply(plugin = "com.google.gms.google-services")

// Config réseau par machine, lue dans local.properties (non commité).
// Ex. pour un téléphone physique : apiHost=192.168.1.42 (et au besoin apiPort=3000).
// Sans rien : défauts adaptés à l'émulateur (10.0.2.2).
val localProps = Properties().apply {
    val f = rootProject.file("local.properties")
    if (f.exists()) f.inputStream().use { load(it) }
}
fun backendProp(key: String, default: String): String =
    localProps.getProperty(key)?.takeIf { it.isNotBlank() } ?: default

// URL du backend et du broker. En dev, construites depuis apiHost/apiPort et
// mqttHost/mqttPort/mqttTls (HTTP / tcp sur le réseau local). En production,
// URL complètes : releaseApiBaseUrl=https://DOMAINE/api/ et
// releaseMqttUrl=wss://DOMAINE/mqtt (voir docker-compose.prod.yml du backend).
fun urlApi(portParDefaut: String): String = backendProp(
    "apiBaseUrl",
    "http://${backendProp("apiHost", "10.0.2.2")}:${backendProp("apiPort", portParDefaut)}/api/"
)
val urlMqtt: String = backendProp(
    "mqttUrl",
    (if (backendProp("mqttTls", "false").toBoolean()) "ssl" else "tcp") +
        "://${backendProp("mqttHost", backendProp("apiHost", "10.0.2.2"))}:${backendProp("mqttPort", "1883")}"
)
val releaseApiBaseUrl: String = backendProp("releaseApiBaseUrl", "")
val releaseMqttUrl: String = backendProp("releaseMqttUrl", "")

android {
    namespace = "com.lushi.citoyenne"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.lushi.citoyenne"
        minSdk = 24
        targetSdk = 35
        versionCode = 1
        versionName = "1.0"

        // Démarre un serveur simulé avant les tests : aucune requête ne part vers un vrai serveur.
        testInstrumentationRunner = "com.lushi.citoyenne.ServeurSimuleRunner"
        vectorDrawables {
            useSupportLibrary = true
        }

        // Identifiants MQTT partagés : uniquement pour un broker en ligne à compte
        // unique (HiveMQ). Avec le broker du projet, chaque utilisateur reçoit ses
        // propres identifiants au login et ceux-ci restent vides.
        buildConfigField("String",  "MQTT_USER", "\"${backendProp("mqttUser", "")}\"")
        buildConfigField("String",  "MQTT_PASS", "\"${backendProp("mqttPass", "")}\"")

        buildConfigField("String", "API_BASE_URL", "\"${urlApi("3000")}\"")
        buildConfigField("String", "MQTT_URL", "\"$urlMqtt\"")

        // Numéro qui reçoit l'alerte par SMS quand l'envoi par Internet échoue
        // (smsSecours dans local.properties). Vide : bouton SMS masqué.
        buildConfigField("String", "SMS_SECOURS", "\"${backendProp("smsSecours", "")}\"")
    }

    buildTypes {
        debug {
            // Poste de dev : Gitea occupe le 3000, le backend Docker est exposé sur 3005.
            // apiHost/apiPort de local.properties l'emportent (ex. test sur téléphone physique).
            buildConfigField("String", "API_BASE_URL", "\"${urlApi("3005")}\"")
        }
        release {
            // Production : HTTPS et MQTT chiffré obligatoires (vérifié avant le build,
            // et le trafic en clair est de toute façon bloqué hors debug).
            buildConfigField("String", "API_BASE_URL", "\"$releaseApiBaseUrl\"")
            buildConfigField("String", "MQTT_URL", "\"$releaseMqttUrl\"")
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
    implementation("com.google.firebase:firebase-messaging:24.1.2")
    // Android core
    implementation("androidx.core:core-ktx:1.13.1")
    implementation("androidx.core:core-splashscreen:1.0.1")
    implementation("androidx.appcompat:appcompat:1.7.0")
    implementation("com.google.android.material:material:1.12.0")
    implementation("androidx.constraintlayout:constraintlayout:2.1.4")
    implementation("androidx.lifecycle:lifecycle-viewmodel-ktx:2.8.4")
    implementation("androidx.lifecycle:lifecycle-process:2.8.4")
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

    // Envoi différé du SOS quand le réseau manque (survit à la fermeture de l'app)
    implementation("androidx.work:work-runtime-ktx:2.9.1")

    // Tests
    testImplementation("junit:junit:4.13.2")
    testImplementation("org.jetbrains.kotlinx:kotlinx-coroutines-test:1.8.1")
    testImplementation("io.mockk:mockk:1.13.13")
    testImplementation("androidx.arch.core:core-testing:2.2.0")
    testImplementation("com.squareup.okhttp3:mockwebserver:4.12.0")
    androidTestImplementation("androidx.test.ext:junit:1.2.1")
    androidTestImplementation("androidx.test:core:1.6.1")
    androidTestImplementation("androidx.test:rules:1.6.1")
    androidTestImplementation("androidx.test:runner:1.6.2")
    // Même version qu'OkHttp (logging-interceptor 4.12.0).
    androidTestImplementation("com.squareup.okhttp3:mockwebserver:4.12.0")
    // NB : pas d'Espresso — son injection d'événements est incompatible avec l'API 37
    // de l'émulateur (NoSuchMethodException InputManager.getInstance). On pilote l'UI
    // via ActivityScenario.onActivity + waitForIdleSync à la place.
}

// Un build release ne doit jamais partir avec une adresse en clair ou vide.
tasks.matching { it.name == "preReleaseBuild" }.configureEach {
    doFirst {
        if (!releaseApiBaseUrl.startsWith("https://") ||
            !(releaseMqttUrl.startsWith("wss://") || releaseMqttUrl.startsWith("ssl://"))
        ) {
            throw GradleException(
                "Build release : définir releaseApiBaseUrl (https://…/api/) et " +
                    "releaseMqttUrl (wss://…/mqtt) dans local.properties."
            )
        }
    }
}
