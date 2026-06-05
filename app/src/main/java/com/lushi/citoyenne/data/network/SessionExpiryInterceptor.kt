package com.lushi.citoyenne.data.network

import okhttp3.Interceptor
import okhttp3.Response

/**
 * Détecte les 401 sur les requêtes **authentifiées** (en-tête Authorization présent)
 * et signale une expiration de session via [SessionManager]. On exclut ainsi les 401
 * de `auth/login` (mauvais identifiants), qui n'ont pas d'en-tête Authorization.
 */
class SessionExpiryInterceptor : Interceptor {
    override fun intercept(chain: Interceptor.Chain): Response {
        val request = chain.request()
        val response = chain.proceed(request)
        if (response.code == 401 && request.header("Authorization") != null) {
            SessionManager.signalerExpiration()
        }
        return response
    }
}
