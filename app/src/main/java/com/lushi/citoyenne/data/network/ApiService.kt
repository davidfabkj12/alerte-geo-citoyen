package com.lushi.citoyenne.data.network

import com.lushi.citoyenne.data.model.AuthResponse
import com.lushi.citoyenne.data.model.LoginRequest
import com.lushi.citoyenne.data.model.RegisterRequest
import com.lushi.citoyenne.data.model.CreateAlerteRequest
import com.lushi.citoyenne.data.model.CreateAlerteResponse
import com.lushi.citoyenne.data.model.MesAlertesResponse
import com.lushi.citoyenne.data.model.AnnulerAlerteResponse
import com.lushi.citoyenne.data.model.ProchesResponse
import com.lushi.citoyenne.data.model.InvitationsResponse
import com.lushi.citoyenne.data.model.InviterProcheRequest
import com.lushi.citoyenne.data.model.RepondreInvitationRequest
import com.lushi.citoyenne.data.model.ProcheActionResponse
import com.lushi.citoyenne.data.model.RechercheResponse
import com.lushi.citoyenne.data.model.MqttIdentifiantsResponse
import com.lushi.citoyenne.data.model.ConfigUrgenceResponse
import retrofit2.Response
import retrofit2.http.Body
import retrofit2.http.DELETE
import retrofit2.http.GET
import retrofit2.http.Header
import retrofit2.http.PATCH
import retrofit2.http.POST
import retrofit2.http.Path
import retrofit2.http.Query

interface ApiService {

    @POST("auth/login")
    suspend fun login(@Body request: LoginRequest): Response<AuthResponse>

    @POST("auth/register")
    suspend fun register(@Body request: RegisterRequest): Response<AuthResponse>

    /** Identifiants MQTT personnels (session ouverte avant leur mise en place). */
    @GET("auth/mqtt")
    suspend fun identifiantsMqtt(
        @Header("Authorization") token: String
    ): Response<MqttIdentifiantsResponse>

    /** Numéros d'urgence à proposer quand aucun secouriste n'est disponible. */
    @GET("config/urgence")
    suspend fun configUrgence(
        @Header("Authorization") token: String
    ): Response<ConfigUrgenceResponse>

    @POST("alertes")
    suspend fun createAlerte(
        @Header("Authorization") token: String,
        @Body request: CreateAlerteRequest
    ): Response<CreateAlerteResponse>

    @GET("alertes/mes-alertes")
    suspend fun mesAlertes(
        @Header("Authorization") token: String
    ): Response<MesAlertesResponse>

    @PATCH("alertes/{id}/annuler")
    suspend fun annulerAlerte(
        @Header("Authorization") token: String,
        @Path("id") id: String
    ): Response<AnnulerAlerteResponse>

    @GET("proches")
    suspend fun mesProches(
        @Header("Authorization") token: String
    ): Response<ProchesResponse>

    @GET("proches/invitations")
    suspend fun invitationsRecues(
        @Header("Authorization") token: String
    ): Response<InvitationsResponse>

    @GET("proches/recherche")
    suspend fun rechercherCitoyens(
        @Header("Authorization") token: String,
        @Query("q") q: String
    ): Response<RechercheResponse>

    @POST("proches")
    suspend fun inviterProche(
        @Header("Authorization") token: String,
        @Body request: InviterProcheRequest
    ): Response<ProcheActionResponse>

    @PATCH("proches/{id}")
    suspend fun repondreInvitation(
        @Header("Authorization") token: String,
        @Path("id") id: String,
        @Body request: RepondreInvitationRequest
    ): Response<ProcheActionResponse>

    @DELETE("proches/{id}")
    suspend fun retirerProche(
        @Header("Authorization") token: String,
        @Path("id") id: String
    ): Response<ProcheActionResponse>
}