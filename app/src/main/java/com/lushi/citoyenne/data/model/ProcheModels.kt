package com.lushi.citoyenne.data.model

// --- Réseau de proches (GET/POST/PATCH/DELETE /api/proches) ---

/** Un proche de mon réseau (personne que j'ai invitée). */
data class Proche(
    val id: String,
    val proche_utilisateur_id: String?,
    val statut_invitation: String,   // invite | accepte | refuse | revoque
    val partage_position: Boolean = false,
    val nom: String,
    val prenom: String,
    val email: String,
    val telephone: String?,
    val created_at: String?
)

data class ProchesResponse(
    val success: Boolean,
    val message: String?,
    val data: List<Proche>?
)

/** Une invitation que j'ai reçue (le « demandeur » est celui qui m'a invité). */
data class Invitation(
    val id: String,
    val statut_invitation: String,
    val nom: String,
    val prenom: String,
    val email: String,
    val telephone: String?,
    val created_at: String?
)

data class InvitationsResponse(
    val success: Boolean,
    val message: String?,
    val data: List<Invitation>?
)

/**
 * Alerte déclenchée par un proche, reçue en temps réel sur `proches/alerte/{userId}`.
 * Permet de prévenir l'utilisateur qu'une personne de son réseau a besoin d'aide.
 */
data class ProcheAlerteNotif(
    val alerte_id: String,
    val citoyen_id: String?,
    val nom: String?,
    val prenom: String?,
    val latitude: Double?,
    val longitude: Double?,
    val type: String?
)

/**
 * Profil léger renvoyé par la recherche de citoyens à inviter. Le backend ne
 * renvoie plus l'email ni le téléphone, seulement un contact masqué
 * (« +243 ••• ••• 12 ») pour reconnaître la personne.
 */
data class CitoyenRecherche(
    val id: String,
    val nom: String,
    val prenom: String,
    val contact: String?
)

data class RechercheResponse(
    val success: Boolean,
    val message: String?,
    val data: List<CitoyenRecherche>?
)

/** Invitation : par email saisi, OU par identifiant choisi dans la recherche (un seul des deux). */
data class InviterProcheRequest(
    val email: String? = null,
    val utilisateur_id: String? = null
)

data class RepondreInvitationRequest(val reponse: String) // accepte | refuse

/** Réponse normalisée sans payload utile (invitation, réponse, suppression). */
data class ProcheActionResponse(
    val success: Boolean,
    val message: String?
)