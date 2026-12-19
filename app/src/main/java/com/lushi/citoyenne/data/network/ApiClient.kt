package com.lushi.citoyenne.data.network

import com.lushi.citoyenne.BuildConfig
import okhttp3.OkHttpClient
import okhttp3.logging.HttpLoggingInterceptor
import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory
import java.util.concurrent.TimeUnit

object ApiClient {

    // URL du backend et du broker (build.gradle.kts / local.properties) : en dev,
    // http://IP:port/api/ et tcp://IP:1883 ; en release, https://DOMAINE/api/ et
    // wss://DOMAINE/mqtt (MQTT sur WebSocket chiffré, derrière Caddy).
    private val BASE_URL = System.getProperty(PROPRIETE_URL_TEST)
        ?.takeIf { BuildConfig.DEBUG }
        ?: BuildConfig.API_BASE_URL

    /**
     * Propriété système lue en debug uniquement : les tests instrumentés y placent
     * l'adresse d'un serveur simulé, pour qu'aucune requête n'atteigne un vrai serveur.
     */
    const val PROPRIETE_URL_TEST = "lushisure.api.url.test"

    /** URL du broker MQTT. */
    val BROKER_URL: String = BuildConfig.MQTT_URL

    /**
     * Identifiants MQTT partagés (broker en ligne à compte unique). Vides avec le
     * broker du projet : chaque utilisateur y a ses identifiants, reçus au login.
     */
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