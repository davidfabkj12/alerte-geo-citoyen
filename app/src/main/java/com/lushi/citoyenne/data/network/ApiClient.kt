package com.lushi.citoyenne.data.network

import com.lushi.citoyenne.BuildConfig
import okhttp3.OkHttpClient
import okhttp3.logging.HttpLoggingInterceptor
import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory
import java.util.concurrent.TimeUnit

object ApiClient {

    // Hôte + port REST du backend, externalisés dans build.gradle.kts
    // (buildConfigField API_HOST / API_PORT).
    private val HOST = BuildConfig.API_HOST

    private val BASE_URL = "http://$HOST:${BuildConfig.API_PORT}/api/"

    // Broker MQTT configurable (build.gradle.kts / local.properties) : LOCAL
    // (tcp://…:1883, Mosquitto) ou ONLINE (ssl://…:8883, ex. HiveMQ Cloud, TLS).
    private val MQTT_SCHEME = if (BuildConfig.MQTT_TLS) "ssl" else "tcp"

    /** URL du broker MQTT. */
    val BROKER_URL = "$MQTT_SCHEME://${BuildConfig.MQTT_HOST}:${BuildConfig.MQTT_PORT}"

    /** Identifiants MQTT (vides en local Mosquitto ; requis par HiveMQ Cloud). */
    val MQTT_USER: String = BuildConfig.MQTT_USER
    val MQTT_PASS: String = BuildConfig.MQTT_PASS

    // Corps des requêtes journalisés en debug uniquement : ils contiennent le mot
    // de passe au login et le JWT de chaque appel. Rien en release.
    private val loggingInterceptor = HttpLoggingInterceptor().apply {
        level = if (BuildConfig.DEBUG) HttpLoggingInterceptor.Level.BODY
                else HttpLoggingInterceptor.Level.NONE
    }

    private val okHttpClient = OkHttpClient.Builder()
        .addInterceptor(loggingInterceptor)
        .addInterceptor(SessionExpiryInterceptor())
        .connectTimeout(30, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .writeTimeout(30, TimeUnit.SECONDS)
        .build()

    val retrofit: Retrofit = Retrofit.Builder()
        .baseUrl(BASE_URL)
        .client(okHttpClient)
        .addConverterFactory(GsonConverterFactory.create())
        .build()
}