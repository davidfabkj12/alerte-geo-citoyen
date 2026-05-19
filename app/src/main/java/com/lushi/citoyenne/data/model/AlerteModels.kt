package com.lushi.citoyenne.data.model

data class CreateAlerteRequest(
    val latitude: Double,
    val longitude: Double,
    val type_incident: String,
    val description: String? = null
)

data class CreateAlerteResponse(
    val success: Boolean,
    val message: String?,
    val data: AlerteData?
)

data class AlerteData(
    val id: String,
    val statut: String,
    val type_incident: String,
    val latitude: Double,
    val longitude: Double,
    val created_at: String?
)