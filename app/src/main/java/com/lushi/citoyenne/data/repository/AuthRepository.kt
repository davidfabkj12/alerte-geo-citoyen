package com.lushi.citoyenne.data.repository

import com.google.gson.Gson
import com.lushi.citoyenne.data.local.TokenManager
import com.lushi.citoyenne.data.model.AuthResponse
import com.lushi.citoyenne.data.model.LoginRequest
import com.lushi.citoyenne.data.model.MqttIdentifiants
import com.lushi.citoyenne.data.model.RegisterRequest
import com.lushi.citoyenne.data.network.ApiService
import com.lushi.citoyenne.util.messageReseau
import retrofit2.Response

sealed class AuthResult<out T> {
    data class Success<T>(val data: T) : AuthResult<T>()

    /**
     * [reseau] : l'échec vient du réseau (pas de connexion, délai dépassé) ou, pour l'envoi
     * d'un SOS, d'une panne du serveur (5xx), pas d'un refus. Un SOS dans ce cas est mis en attente et renvoyé plus tard.
     * [codeHttp] : code de la réponse quand le serveur a répondu à l'envoi d'un SOS, sinon null.
     */
    data class Error(
        val message: String,
        val reseau: Boolean = false,
        val codeHttp: Int? = null
    ) : AuthResult<Nothing>()
}

class AuthRepository(
    private val apiService: ApiService,
    private val tokenManager: TokenManager
) {

    suspend fun login(email: String, password: String): AuthResult<Unit> {
        return try {
            val response = apiService.login(LoginRequest(email, password))
            if (response.isSuccessful && response.body()?.success == true) {
                val data = response.body()!!.data!!
                tokenManager.saveToken(data.token)
                tokenManager.saveUserId(data.user.id)
                tokenManager.saveUserRole(data.user.role)
                tokenManager.saveUserName(data.user.nom, data.user.prenom)
                tokenManager.saveContact(data.user.email, data.user.telephone)
                data.mqtt?.let { tokenManager.saveMqttIdentifiants(it) }
                AuthResult.Success(Unit)
            } else {
                AuthResult.Error(messageErreur(response, "Identifiants incorrects"))
            }
        } catch (e: Exception) {
            AuthResult.Error(messageReseau(e))
        }
    }

    suspend fun register(
        nom: String,
        prenom: String,
        telephone: String,
        email: String,
        password: String
    ): AuthResult<Unit> {
        return try {
            val response = apiService.register(
                RegisterRequest(nom, prenom, telephone, email, password)
            )
            if (response.isSuccessful && response.body()?.success == true) {
                val data = response.body()!!.data!!
                tokenManager.saveToken(data.token)
                tokenManager.saveUserId(data.user.id)
                tokenManager.saveUserRole(data.user.role)
                tokenManager.saveUserName(data.user.nom, data.user.prenom)
                tokenManager.saveContact(data.user.email, data.user.telephone)
                data.mqtt?.let { tokenManager.saveMqttIdentifiants(it) }
                AuthResult.Success(Unit)
            } else {
                AuthResult.Error(messageErreur(response, "Erreur lors de l'inscription"))
            }
        } catch (e: Exception) {
            AuthResult.Error(messageReseau(e))
        }
    }

    /**
     * Identifiants MQTT personnels : ceux reçus au login, sinon demandés au backend
     * (session ouverte avant leur mise en place) puis mémorisés. null si le backend
     * n'en fournit pas (broker à compte partagé) ou s'il est injoignable.
     */
    suspend fun identifiantsMqtt(): MqttIdentifiants? {
        tokenManager.getMqttIdentifiants()?.let { return it }
        val token = tokenManager.getToken() ?: return null
        return try {
            val r = apiService.identifiantsMqtt("Bearer $token")
            r.body()?.data?.takeIf { r.isSuccessful }?.also { tokenManager.saveMqttIdentifiants(it) }
        } catch (e: Exception) {
            null
        }
    }

    /**
     * Extrait le message d'erreur renvoyé par le serveur.
     * - Réponse 2xx mais success=false : le message est dans le corps.
     * - Statut d'erreur (4xx/5xx, ex. 403 compte suspendu, 409 email déjà utilisé) :
     *   Retrofit place le corps dans errorBody(), pas body() → on le parse ici.
     * Repli sur [fallback] si rien d'exploitable.
     */
    private fun messageErreur(response: Response<AuthResponse>, fallback: String): String {
        response.body()?.message?.let { if (it.isNotBlank()) return it }
        response.errorBody()?.string()?.let { raw ->
            if (raw.isNotBlank()) {
                try {
                    Gson().fromJson(raw, AuthResponse::class.java)?.message
                        ?.let { if (it.isNotBlank()) return it }
                } catch (_: Exception) {
                    // Corps non-JSON : on ignore et on retombe sur le fallback
                }
            }
        }
        return fallback
    }
}