package com.lushi.citoyenne.data.model

import com.google.gson.annotations.SerializedName

// --- Requêtes ---

data class LoginRequest(
    val email: String,
    val password: String
)

data class RegisterRequest(
    val nom: String,
    val prenom: String,
    val telephone: String,
    val email: String,
    val password: String,
    val role: String = "citoyen"
)

// --- Réponses ---

data class AuthResponse(
    val success: Boolean,
    val message: String?,
    val data: AuthData?
)

data class AuthData(
    val token: String,
    val user: UserData
)

data class UserData(
    val id: String,
    val nom: String,
    val prenom: String,
    val email: String,
    val telephone: String,
    val role: String
)