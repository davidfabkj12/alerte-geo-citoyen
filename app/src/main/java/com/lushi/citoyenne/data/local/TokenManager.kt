package com.lushi.citoyenne.data.local

import android.content.Context
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey
import com.lushi.citoyenne.data.model.MqttIdentifiants

class TokenManager(context: Context) {

    private val masterKey = MasterKey.Builder(context)
        .setKeyScheme(MasterKey.KeyScheme.AES256_GCM)
        .build()

    private val prefs = EncryptedSharedPreferences.create(
        context,
        "alerte_geo_prefs",
        masterKey,
        EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
        EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM
    )

    fun saveToken(token: String) {
        prefs.edit().putString(KEY_TOKEN, token).apply()
    }

    fun getToken(): String? {
        return prefs.getString(KEY_TOKEN, null)
    }

    fun saveUserId(id: String) {
        prefs.edit().putString(KEY_USER_ID, id).apply()
    }

    fun getUserId(): String? {
        return prefs.getString(KEY_USER_ID, null)
    }

    fun saveUserRole(role: String) {
        prefs.edit().putString(KEY_ROLE, role).apply()
    }

    fun getUserRole(): String? {
        return prefs.getString(KEY_ROLE, null)
    }

    fun saveUserName(nom: String, prenom: String) {
        prefs.edit()
            .putString(KEY_NOM, nom)
            .putString(KEY_PRENOM, prenom)
            .apply()
    }

    fun getUserName(): String {
        val nom    = prefs.getString(KEY_NOM, "") ?: ""
        val prenom = prefs.getString(KEY_PRENOM, "") ?: ""
        return "$prenom $nom".trim()
    }

    fun saveContact(email: String, telephone: String) {
        prefs.edit()
            .putString(KEY_EMAIL, email)
            .putString(KEY_TELEPHONE, telephone)
            .apply()
    }

    fun getEmail(): String = prefs.getString(KEY_EMAIL, "") ?: ""

    fun getTelephone(): String = prefs.getString(KEY_TELEPHONE, "") ?: ""

    /** Identifiants MQTT personnels (null : pas encore reçus, ou broker à compte partagé). */
    fun saveMqttIdentifiants(ids: MqttIdentifiants) {
        prefs.edit()
            .putString(KEY_MQTT_USER, ids.username)
            .putString(KEY_MQTT_PASS, ids.password)
            .apply()
    }

    fun getMqttIdentifiants(): MqttIdentifiants? {
        val u = prefs.getString(KEY_MQTT_USER, null) ?: return null
        val p = prefs.getString(KEY_MQTT_PASS, null) ?: return null
        return MqttIdentifiants(u, p)
    }

    /** SOS en attente d'envoi (JSON, voir SosEnAttenteLocal), chiffré comme le reste. */
    fun saveSosEnAttente(json: String) {
        prefs.edit().putString(KEY_SOS_EN_ATTENTE, json).commit() // écrit tout de suite : l'app peut être tuée
    }

    fun getSosEnAttente(): String? = prefs.getString(KEY_SOS_EN_ATTENTE, null)

    fun clearSosEnAttente() {
        prefs.edit().remove(KEY_SOS_EN_ATTENTE).commit()
    }

    /** Motif du refus d'un SOS envoyé en différé, en attente d'affichage. */
    fun saveSosRefuse(message: String) {
        prefs.edit().putString(KEY_SOS_REFUSE, message).commit()
    }

    fun getSosRefuse(): String? = prefs.getString(KEY_SOS_REFUSE, null)

    fun clearSosRefuse() {
        prefs.edit().remove(KEY_SOS_REFUSE).commit()
    }

    fun isLoggedIn(): Boolean = getToken() != null

    fun clear() {
        prefs.edit().clear().apply()
    }

    companion object {
        private const val KEY_TOKEN   = "jwt_token"
        private const val KEY_USER_ID = "user_id"
        private const val KEY_ROLE    = "user_role"
        private const val KEY_NOM       = "user_nom"
        private const val KEY_PRENOM    = "user_prenom"
        private const val KEY_EMAIL     = "user_email"
        private const val KEY_TELEPHONE = "user_telephone"
        private const val KEY_MQTT_USER = "mqtt_user"
        private const val KEY_MQTT_PASS = "mqtt_pass"
        private const val KEY_SOS_EN_ATTENTE = "sos_en_attente"
        private const val KEY_SOS_REFUSE = "sos_refuse"
    }
}