package com.lushi.citoyenne.data.local

import com.google.gson.Gson

/**
 * SOS déclenché mais pas encore reçu par le serveur (pas de réseau, ou réponse
 * perdue). [cle] identifie l'alerte : renvoyée à chaque tentative, elle permet au
 * serveur de reconnaître un rejeu et de ne jamais créer l'alerte deux fois.
 * [declencheeAt] : heure du SOS sur le téléphone (ISO 8601, UTC).
 */
data class SosEnAttente(
    val cle: String,
    val typeIncident: String,
    val latitude: Double,
    val longitude: Double,
    val description: String?,
    val declencheeAt: String,
    // Précision (mètres) et heure de la position ; nulles dans un SOS mémorisé
    // par une version précédente de l'application.
    val precisionM: Float? = null,
    val positionAt: String? = null
)

/** Mémorisation du SOS en attente d'envoi (au plus un à la fois). */
interface SosEnAttenteStore {
    fun sauver(sos: SosEnAttente)
    fun lire(): SosEnAttente?
    fun effacer()

    /**
     * Refus définitif du serveur pour un SOS envoyé en différé. Conservé jusqu'à ce
     * que l'écran d'alerte l'affiche : la notification peut être refusée ou balayée.
     */
    fun noterRefus(message: String)
    fun lireRefus(): String?
    fun effacerRefus()
}

/**
 * Stockage dans les préférences chiffrées du [TokenManager] : la position du
 * citoyen n'est pas écrite en clair, et une déconnexion efface aussi le SOS en attente.
 */
class SosEnAttenteLocal(private val tokenManager: TokenManager) : SosEnAttenteStore {
    private val gson = Gson()

    override fun sauver(sos: SosEnAttente) = tokenManager.saveSosEnAttente(gson.toJson(sos))

    override fun lire(): SosEnAttente? = tokenManager.getSosEnAttente()?.let {
        try { gson.fromJson(it, SosEnAttente::class.java) } catch (e: Exception) { null }
    }

    override fun effacer() = tokenManager.clearSosEnAttente()

    override fun noterRefus(message: String) = tokenManager.saveSosRefuse(message)

    override fun lireRefus(): String? = tokenManager.getSosRefuse()

    override fun effacerRefus() = tokenManager.clearSosRefuse()
}
