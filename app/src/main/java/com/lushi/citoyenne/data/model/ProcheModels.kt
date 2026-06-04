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

data class InviterProcheRequest(val email: String)

data class RepondreInvitationRequest(val reponse: String) // accepte | refuse

/** Réponse normalisée sans payload utile (invitation, réponse, suppression). */
data class ProcheActionResponse(
    val success: Boolean,
    val message: String?
)