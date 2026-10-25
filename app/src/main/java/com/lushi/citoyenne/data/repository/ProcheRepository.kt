package com.lushi.citoyenne.data.repository

import com.google.gson.Gson
import com.lushi.citoyenne.data.local.TokenManager
import com.lushi.citoyenne.data.model.CitoyenRecherche
import com.lushi.citoyenne.data.model.Invitation
import com.lushi.citoyenne.data.model.InviterProcheRequest
import com.lushi.citoyenne.data.model.Proche
import com.lushi.citoyenne.data.model.ProcheActionResponse
import com.lushi.citoyenne.data.model.RepondreInvitationRequest
import com.lushi.citoyenne.data.network.ApiService
import com.lushi.citoyenne.util.messageReseau
import retrofit2.Response

class ProcheRepository(
    private val apiService: ApiService,
    private val tokenManager: TokenManager
) {

    suspend fun mesProches(): AuthResult<List<Proche>> = appel { token ->
        val response = apiService.mesProches(token)
        if (response.isSuccessful && response.body()?.success == true) {
            AuthResult.Success(response.body()!!.data ?: emptyList())
        } else {
            AuthResult.Error(messageErreur(response, "Impossible de charger vos proches"))
        }
    }

    suspend fun invitationsRecues(): AuthResult<List<Invitation>> = appel { token ->
        val response = apiService.invitationsRecues(token)
        if (response.isSuccessful && response.body()?.success == true) {
            AuthResult.Success(response.body()!!.data ?: emptyList())
        } else {
            AuthResult.Error(messageErreur(response, "Impossible de charger les invitations"))
        }
    }

    suspend fun rechercher(q: String): AuthResult<List<CitoyenRecherche>> = appel { token ->
        val response = apiService.rechercherCitoyens(token, q)
        if (response.isSuccessful && response.body()?.success == true) {
            AuthResult.Success(response.body()!!.data ?: emptyList())
        } else {
            AuthResult.Error(messageErreur(response, "Recherche impossible"))
        }
    }

    suspend fun inviter(email: String): AuthResult<String> = appel { token ->
        val response = apiService.inviterProche(token, InviterProcheRequest(email = email))
        actionResult(response, "Invitation envoyée", "Impossible d'envoyer l'invitation")
    }

    /** Invite un citoyen choisi dans les résultats de recherche (par son identifiant). */
    suspend fun inviterParId(utilisateurId: String): AuthResult<String> = appel { token ->
        val response = apiService.inviterProche(token, InviterProcheRequest(utilisateur_id = utilisateurId))
        actionResult(response, "Invitation envoyée", "Impossible d'envoyer l'invitation")
    }

    suspend fun repondre(id: String, reponse: String): AuthResult<String> = appel { token ->
        val response = apiService.repondreInvitation(token, id, RepondreInvitationRequest(reponse))
        actionResult(response, "Réponse enregistrée", "Impossible de répondre à l'invitation")
    }

    suspend fun retirer(id: String): AuthResult<String> = appel { token ->
        val response = apiService.retirerProche(token, id)
        actionResult(response, "Proche retiré", "Impossible de retirer ce proche")
    }

    /** Récupère le token et enveloppe l'appel (gestion réseau + session expirée). */
    private suspend fun <T> appel(
        bloc: suspend (token: String) -> AuthResult<T>
    ): AuthResult<T> {
        return try {
            val token = tokenManager.getToken()
                ?: return AuthResult.Error("Session expirée, reconnectez-vous")
            bloc("Bearer $token")
        } catch (e: Exception) {
            AuthResult.Error(messageReseau(e))
        }
    }

    /** Traduit une réponse d'action (succès → message serveur, sinon erreur). */
    private fun actionResult(
        response: Response<ProcheActionResponse>,
        succesParDefaut: String,
        echecParDefaut: String
    ): AuthResult<String> {
        return if (response.isSuccessful && response.body()?.success == true) {
            AuthResult.Success(response.body()?.message ?: succesParDefaut)
        } else {
            AuthResult.Error(messageErreur(response, echecParDefaut))
        }
    }

    /**
     * Lit le message d'erreur du serveur. Sur 4xx/5xx Retrofit place le corps dans
     * errorBody() (pas body()) → on le parse ici. Repli sur [fallback].
     */
    private fun messageErreur(response: Response<*>, fallback: String): String {
        (response.body() as? ProcheActionResponse)?.message?.let {
            if (it.isNotBlank()) return it
        }
        response.errorBody()?.string()?.let { raw ->
            if (raw.isNotBlank()) {
                try {
                    Gson().fromJson(raw, ProcheActionResponse::class.java)?.message
                        ?.let { if (it.isNotBlank()) return it }
                } catch (_: Exception) {
                    // Corps non-JSON : repli sur le fallback
                }
            }
        }
        return fallback
    }
}