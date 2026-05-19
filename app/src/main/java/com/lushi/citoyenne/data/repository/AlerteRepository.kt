package com.lushi.citoyenne.data.repository

import com.lushi.citoyenne.data.local.TokenManager
import com.lushi.citoyenne.data.model.AlerteData
import com.lushi.citoyenne.data.model.CreateAlerteRequest
import com.lushi.citoyenne.data.network.ApiService

class AlerteRepository(
    private val apiService: ApiService,
    private val tokenManager: TokenManager
) {

    suspend fun creerAlerte(
        latitude: Double,
        longitude: Double,
        typeIncident: String,
        description: String? = null
    ): AuthResult<AlerteData> {
        return try {
            val token = tokenManager.getToken()
                ?: return AuthResult.Error("Session expirée, reconnectez-vous")

            val response = apiService.createAlerte(
                token = "Bearer $token",
                request = CreateAlerteRequest(
                    latitude = latitude,
                    longitude = longitude,
                    type_incident = typeIncident,
                    description = description
                )
            )

            if (response.isSuccessful && response.body()?.success == true) {
                val data = response.body()!!.data!!
                AuthResult.Success(data)
            } else {
                val message = response.body()?.message ?: "Erreur lors de l'envoi de l'alerte"
                AuthResult.Error(message)
            }
        } catch (e: Exception) {
            AuthResult.Error("Vérifiez votre connexion réseau")
        }
    }
}