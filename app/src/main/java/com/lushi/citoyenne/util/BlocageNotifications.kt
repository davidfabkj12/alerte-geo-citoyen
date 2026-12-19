package com.lushi.citoyenne.util

import android.app.NotificationManager

/** Ce qui empêche les alertes de s'afficher quand l'application n'est pas à l'écran. */
enum class BlocageNotifications { AUCUN, APPLICATION, CANAL }

/**
 * [appActivees] : notifications autorisées pour l'application (faux si la permission
 * POST_NOTIFICATIONS est refusée sur Android 13+, ou si elles sont coupées dans les réglages).
 * [importanceCanal] : importance du canal des alertes, null s'il n'existe pas encore.
 */
fun blocageNotifications(appActivees: Boolean, importanceCanal: Int?): BlocageNotifications = when {
    !appActivees -> BlocageNotifications.APPLICATION
    importanceCanal == NotificationManager.IMPORTANCE_NONE -> BlocageNotifications.CANAL
    else -> BlocageNotifications.AUCUN
}
