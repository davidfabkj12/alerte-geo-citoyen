package com.lushi.citoyenne.data.repository

import com.lushi.citoyenne.data.local.TokenManager
import com.lushi.citoyenne.data.model.LoginRequest
import com.lushi.citoyenne.data.model.RegisterRequest
import com.lushi.citoyenne.data.network.ApiService

sealed class AuthResult<out T> {
    data class Success<T>(val data: T) : AuthResult<T>()
    data class Error(val message: String) : AuthResult<Nothing>()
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
                AuthResult.Success(Unit)
            } else {
                val message = response.body()?.message ?: "Identifiants incorrects"
                AuthResult.Error(message)
            }
        } catch (e: Exception) {
            AuthResult.Error("Vérifiez votre connexion réseau")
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
                AuthResult.Success(Unit)
            } else {
                val message = response.body()?.message ?: "Erreur lors de l'inscription"
                AuthResult.Error(message)
            }
        } catch (e: Exception) {
            AuthResult.Error("Vérifiez votre connexion réseau")
        }
    }
}