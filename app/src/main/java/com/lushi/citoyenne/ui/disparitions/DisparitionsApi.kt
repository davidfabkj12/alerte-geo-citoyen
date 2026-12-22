package com.lushi.citoyenne.ui.disparitions

import android.content.Context
import com.lushi.citoyenne.data.local.TokenManager
import com.lushi.citoyenne.data.network.ApiClient
import com.lushi.citoyenne.data.network.SessionExpiryInterceptor
import okhttp3.ConnectionPool
import okhttp3.MultipartBody
import okhttp3.OkHttpClient
import okhttp3.ResponseBody
import retrofit2.http.*
import java.util.concurrent.TimeUnit

data class Reponse<T>(val data: T)
data class Ville(val id: String, val nom: String)
data class ProfilVille(val ville_id: String?)
data class Depot(val id: String, val statut: String)
data class Fiche(
    val id: String, val prenom: String, val age: Int, val statut: String,
    val signalement: String, val dernier_lieu: String, val disparition_at: String,
    val numero_urgence: String?, val telephone_famille: String?, val telephone_organisation: String?
) {
    fun contacts(): List<Pair<String, String>> = when (statut) {
        "non_verifiee" -> listOfNotNull(numero_urgence?.let { "Urgences" to it })
        "validee" -> listOfNotNull(telephone_famille?.let { "Famille" to it },
            telephone_organisation?.let { "Organisation" to it })
        else -> emptyList()
    }
}

interface DisparitionsApi {
    @GET("villes") suspend fun villes(): Reponse<List<Ville>>
    @GET("villes/profil/me") suspend fun profil(): Reponse<ProfilVille>
    @PUT("villes/profil/me") suspend fun choisir(@Body choix: okhttp3.RequestBody): Reponse<ProfilVille>
    @GET("disparitions") suspend fun liste(): Reponse<List<Fiche>>
    @GET("disparitions/{id}") suspend fun fiche(@Path("id") id: String): Reponse<Fiche>
    @GET("disparitions/{id}/photo") suspend fun photo(@Path("id") id: String): ResponseBody
    @POST("disparitions") suspend fun declarer(@Body formulaire: MultipartBody): Reponse<Depot>

    companion object {
        // Aucun journal HTTP, même en debug. Ne jamais rejouer un envoi de portrait.
        // Sans nouvelle tentative, une connexion inactive déjà fermée par le serveur ferait
        // échouer la requête suivante : aucune connexion n'est gardée en réserve.
        internal val client = OkHttpClient.Builder()
            .retryOnConnectionFailure(false).followRedirects(false)
            .connectionPool(ConnectionPool(0, 1, TimeUnit.SECONDS))
            .addInterceptor(SessionExpiryInterceptor()).build()

        fun ouvrir(context: Context): DisparitionsApi {
            val session = TokenManager(context.applicationContext)
            val prive = client.newBuilder().addInterceptor { chaine ->
                val jeton = session.getToken() ?: throw java.io.IOException("Session absente")
                chaine.proceed(chaine.request().newBuilder().header("Authorization", "Bearer ${jeton}").build())
            }.build()
            return ApiClient.retrofit.newBuilder().client(prive).build().create(DisparitionsApi::class.java)
        }
    }
}
