package com.lushi.citoyenne.data.network

import com.lushi.citoyenne.data.model.AuthResponse
import com.lushi.citoyenne.data.model.LoginRequest
import com.lushi.citoyenne.data.model.RegisterRequest
import com.lushi.citoyenne.data.model.CreateAlerteRequest
import com.lushi.citoyenne.data.model.CreateAlerteResponse
import retrofit2.Response
import retrofit2.http.Body
import retrofit2.http.Header
import retrofit2.http.POST

interface ApiService {

    @POST("auth/login")
    suspend fun login(@Body request: LoginRequest): Response<AuthResponse>

    @POST("auth/register")
    suspend fun register(@Body request: RegisterRequest): Response<AuthResponse>

    @POST("alertes")
    suspend fun createAlerte(
        @Header("Authorization") token: String,
        @Body request: CreateAlerteRequest
    ): Response<CreateAlerteResponse>
}