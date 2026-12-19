package com.lushi.citoyenne.data.model

data class CreateAlerteRequest(
    val latitude: Double,
    val longitude: Double,
    val type_incident: String,
    val description: String? = null,
    // Clé du SOS, identique à chaque tentative : le serveur ne crée jamais l'alerte
    // deux fois (rejeu après une coupure). Heure du SOS sur le téléphone (ISO 8601).
    val cle_client: String? = null,
    val declenchee_at: String? = null,
    // Qualité de la position : rayon d'incertitude en mètres et heure de la mesure
    // (ISO 8601). Le secouriste est averti d'une position approximative ou ancienne.
    val precision_m: Float? = null,
    val position_at: String? = null
)

data class CreateAlerteResponse(
    val success: Boolean,
    val message: String?,
    val data: CreateAlerteData?
)

/** Le backend imbrique l'alerte créée sous `data.alerte` (+ `data.secouriste`). */
data class CreateAlerteData(
    val alerte: AlerteData,
    val secouriste: SecouristeProche?
)

data class AlerteData(
    val id: String,
    val statut: String,
    val type_incident: String,
    val latitude: Double,
    val longitude: Double,
    val created_at: String?
)

/** Secouriste le plus proche renvoyé à la création (utile pour la carte plus tard). */
data class SecouristeProche(
    val id: String,
    val nom: String?,
    val prenom: String?,
    val distance_metres: Double?
)

// --- Annulation d'alerte (PATCH /alertes/{id}/annuler) ---

data class AnnulerAlerteResponse(
    val success: Boolean,
    val message: String?
)

// --- Historique « Mes alertes » (GET /alertes/mes-alertes) ---

data class MesAlertesResponse(
    val success: Boolean,
    val message: String?,
    val data: List<AlerteHistorique>?
)

data class AlerteHistorique(
    val id: String,
    val type_incident: String,
    val statut: String,
    val latitude: Double,
    val longitude: Double,
    val description: String?,
    val created_at: String?,
    // Secouriste assigné (si prise en charge) — permet de reprendre le suivi au lancement.
    val secouriste: SecouristeNotif? = null,
    // Aucun secouriste disponible pour l'instant (le backend continue de chercher).
    val escaladee: Boolean = false
)

// --- Notification temps réel (MQTT notifications/citoyen/{userId}) ---

data class NotificationCitoyen(
    val alerte_id: String,
    val statut: String,
    val timestamp: String?,
    // Présent dès la prise en charge (en_cours/en_route/sur_place) : secouriste assigné.
    val secouriste: SecouristeNotif? = null,
    // "aucun_secouriste" : personne de disponible dans le rayon ; l'alerte reste
    // active et sera proposée dès qu'un secouriste se libère.
    val escalade: String? = null
)

/** Secouriste assigné joint à la notification (identité + position connue à l'instant t). */
data class SecouristeNotif(
    val id: String,            // utilisateur_id → topic secouristes/position/{id}
    val nom: String?,
    val prenom: String?,
    val telephone: String?,
    val organisation: String?, // raison sociale de la maison mère (hôpital, caserne…)
    val latitude: Double?,
    val longitude: Double?
)

// --- Position temps réel du secouriste (MQTT suivi/citoyen/{userId}, QoS 0) ---
// Le backend ne la diffuse qu'au citoyen secouru, pendant l'intervention.

data class PositionSecouriste(
    val secouriste_id: String?,
    val latitude: Double,
    val longitude: Double,
    val timestamp: String?
)

// --- Numéros d'urgence (GET /config/urgence), configurés par le déploiement ---

data class NumeroUrgence(
    val libelle: String,
    val numero: String
)

data class ConfigUrgence(
    val numeros: List<NumeroUrgence> = emptyList()
)

data class ConfigUrgenceResponse(
    val success: Boolean,
    val message: String?,
    val data: ConfigUrgence?
)
