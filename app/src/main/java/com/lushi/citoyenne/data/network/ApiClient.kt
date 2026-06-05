package com.lushi.citoyenne.data.network

import com.lushi.citoyenne.BuildConfig
import okhttp3.OkHttpClient
import okhttp3.logging.HttpLoggingInterceptor
import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory
import java.util.concurrent.TimeUnit

object ApiClient {

    // Hôte + port REST du backend, externalisés dans build.gradle.kts
    // (buildConfigField API_HOST / API_PORT). Le broker MQTT (1883) partage l'hôte.
    private val HOST = BuildConfig.API_HOST

    private val BASE_URL = "http://$HOST:${BuildConfig.API_PORT}/api/"

    /** URL du broker MQTT (Mosquitto, port 1883). */
    val BROKER_URL = "tcp://$HOST:1883"

    private val loggingInterceptor = HttpLoggingInterceptor().apply {
        level = HttpLoggingInterceptor.Level.BODY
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