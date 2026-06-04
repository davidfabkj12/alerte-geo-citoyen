package com.lushi.citoyenne.util

import java.io.IOException
import java.net.ConnectException
import java.net.SocketTimeoutException
import java.net.UnknownHostException

/**
 * Traduit une exception en message utilisateur clair (français).
 *
 * Centralise ce qui était dupliqué et trop vague dans chaque repository
 * (« Vérifiez votre connexion réseau » pour TOUTE exception). On distingue
 * désormais les cas réseau courants ; les exceptions non-réseau (bugs) ne sont
 * plus déguisées en problème de connexion mais signalées comme inattendues.
 *
 * Ordre important : les sous-types les plus précis d'abord (toutes ces classes
 * dérivent d'IOException).
 */
fun messageReseau(e: Throwable): String = when (e) {
    is SocketTimeoutException ->
        "Le serveur met trop de temps à répondre. Réessayez."
    is UnknownHostException, is ConnectException ->
        "Serveur injoignable. Vérifiez votre connexion."
    is IOException ->
        "Problème de connexion réseau. Réessayez."
    else ->
        "Une erreur inattendue s'est produite. Réessayez."
}
