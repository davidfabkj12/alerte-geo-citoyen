package com.lushi.citoyenne.data.network

import androidx.lifecycle.LiveData
import androidx.lifecycle.MutableLiveData

/**
 * Signale une expiration de session (token invalide/expiré, ou compte suspendu côté
 * backend). Émis par [SessionExpiryInterceptor] sur un 401 d'une requête authentifiée ;
 * observé par l'activité hôte pour déconnecter et revenir à l'écran de login.
 */
object SessionManager {

    private val _expiree = MutableLiveData(false)
    val expiree: LiveData<Boolean> = _expiree

    fun signalerExpiration() {
        _expiree.postValue(true)
    }

    /** À appeler une fois l'expiration traitée, pour éviter un re-déclenchement. */
    fun consommer() {
        _expiree.value = false
    }
}
