package com.lushi.citoyenne.data.repository

import android.util.Log
import com.google.gson.Gson
import com.lushi.citoyenne.BuildConfig
import com.lushi.citoyenne.data.local.TokenManager
import com.lushi.citoyenne.data.model.AlerteData
import com.lushi.citoyenne.data.model.AlerteHistorique
import com.lushi.citoyenne.data.model.AnnulerAlerteResponse
import com.lushi.citoyenne.data.model.CreateAlerteRequest
import com.lushi.citoyenne.data.model.CreateAlerteResponse
import com.lushi.citoyenne.data.model.NumeroUrgence
import com.lushi.citoyenne.data.network.ApiService
import com.lushi.citoyenne.util.messageReseau
import java.io.IOException
import kotlinx.coroutines.CancellationException

class AlerteRepository(
    private val apiService: ApiService,
    private val tokenManager: TokenManager
) {

    suspend fun creerAlerte(
        latitude: Double,
        longitude: Double,
        typeIncident: String,
        description: String? = null,
        cleClient: String? = null,
        declencheeAt: String? = null,
        precisionM: Float? = null,
        positionAt: String? = null
    ): AuthResult<AlerteData> {
        return try {
            val token = tokenManager.getToken()
                ?: return AuthResult.Error("Session expirée, reconnectez-vous")

            // Repère de mesure (test C, bout en bout) : horodatage de l'appareil au
            // moment où l'alerte part. Lu par adb logcat côté banc de mesure
            // (tests-terrain/). Builds debug uniquement.
            if (BuildConfig.DEBUG) {
                Log.i("MesureTestC", "emission ts=${System.currentTimeMillis()} type=$typeIncident")
            }

            val response = apiService.createAlerte(
                token = "Bearer $token",
                request = CreateAlerteRequest(
                    latitude = latitude,
                    longitude = longitude,
                    type_incident = typeIncident,
                    description = description,
                    cle_client = cleClient,
                    declenchee_at = declencheeAt,
                    precision_m = precisionM,
                    position_at = positionAt
                )
            )

            if (response.isSuccessful && response.body()?.success == true) {
                // L'alerte est imbriquée sous data.alerte (le backend renvoie aussi data.secouriste).
                val alerte = response.body()!!.data!!.alerte
                if (BuildConfig.DEBUG) {
                    Log.i("MesureTestC", "emise id=${alerte.id} ts=${System.currentTimeMillis()}")
                }
                AuthResult.Success(alerte)
            } else {
                // Message serveur lu sur errorBody pour les 4xx/5xx (ex. 409 « alerte déjà en cours »).
                // 5xx = panne passagère, pas un refus : le SOS sera renvoyé, comme sans réseau.
                AuthResult.Error(
                    messageErreurCreation(response),
                    reseau = response.code() >= 500,
                    codeHttp = response.code()
                )
            }
        } catch (e: CancellationException) {
            // Envoi interrompu (tâche arrêtée, écran fermé) : ce n'est pas un refus, le SOS doit rester en attente.
            throw e
        } catch (e: Exception) {
            // IOException = pas de réseau / délai dépassé : le SOS pourra être renvoyé.
            AuthResult.Error(messageReseau(e), reseau = e is IOException)
        }
    }

    suspend fun annulerAlerte(alerteId: String): AuthResult<Unit> {
        return try {
            val token = tokenManager.getToken()
                ?: return AuthResult.Error("Session expirée, reconnectez-vous")

            val response = apiService.annulerAlerte(token = "Bearer $token", id = alerteId)

            if (response.isSuccessful && response.body()?.success == true) {
                AuthResult.Success(Unit)
            } else {
                AuthResult.Error(messageErreurAnnulation(response))
            }
        } catch (e: Exception) {
            AuthResult.Error(messageReseau(e))
        }
    }

    /** Lit le message serveur, y compris sur statut d'erreur (errorBody pour 4xx/5xx). */
    private fun messageErreurAnnulation(
        response: retrofit2.Response<AnnulerAlerteResponse>
    ): String {
        response.body()?.message?.let { if (it.isNotBlank()) return it }
        response.errorBody()?.string()?.let { raw ->
            if (raw.isNotBlank()) {
                try {
                    Gson().fromJson(raw, AnnulerAlerteResponse::class.java)?.message
                        ?.let { if (it.isNotBlank()) return it }
                } catch (_: Exception) { /* corps non-JSON */ }
            }
        }
        return "Impossible d'annuler l'alerte"
    }

    /** Idem pour la création (ex. 409 « Vous avez déjà une alerte en cours »). */
    private fun messageErreurCreation(
        response: retrofit2.Response<CreateAlerteResponse>
    ): String {
        response.body()?.message?.let { if (it.isNotBlank()) return it }
        response.errorBody()?.string()?.let { raw ->
            if (raw.isNotBlank()) {
                try {
                    Gson().fromJson(raw, CreateAlerteResponse::class.java)?.message
                        ?.let { if (it.isNotBlank()) return it }
                } catch (_: Exception) { /* corps non-JSON */ }
            }
        }
        return "Erreur lors de l'envoi de l'alerte"
    }

    /** Numéros d'urgence configurés côté serveur (liste vide si indisponible). */
    suspend fun numerosUrgence(): List<NumeroUrgence> {
        return try {
            val token = tokenManager.getToken() ?: return emptyList()
            val r = apiService.configUrgence("Bearer $token")
            if (r.isSuccessful) r.body()?.data?.numeros.orEmpty() else emptyList()
        } catch (e: Exception) {
            emptyList()
        }
    }

    suspend fun mesAlertes(): AuthResult<List<AlerteHistorique>> {
        return try {
            val token = tokenManager.getToken()
                ?: return AuthResult.Error("Session expirée, reconnectez-vous")

            val response = apiService.mesAlertes(token = "Bearer $token")

            if (response.isSuccessful && response.body()?.success == true) {
                AuthResult.Success(response.body()!!.data ?: emptyList())
            } else {
                val message = response.body()?.message ?: "Impossible de charger vos alertes"
                AuthResult.Error(message)
            }
        } catch (e: Exception) {
            AuthResult.Error(messageReseau(e))
        }
    }
}