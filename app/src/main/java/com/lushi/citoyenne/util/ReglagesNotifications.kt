package com.lushi.citoyenne.util

import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.app.NotificationManagerCompat

/** État actuel des notifications d'alerte de l'application. */
fun Context.blocageNotifications(): BlocageNotifications {
    val importance = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
        getSystemService(NotificationManager::class.java)
            ?.getNotificationChannel(NotificationHelper.CANAL_PROCHES)?.importance
    } else null
    return blocageNotifications(NotificationManagerCompat.from(this).areNotificationsEnabled(), importance)
}

/**
 * Réglage système à ouvrir pour lever [blocage]. Après deux refus, Android ne montre plus
 * la demande de permission : les réglages restent le seul moyen sûr de la rétablir.
 */
fun Context.intentReglagesNotifications(blocage: BlocageNotifications): Intent = when {
    Build.VERSION.SDK_INT < Build.VERSION_CODES.O -> intentDetailsApplication()
    blocage == BlocageNotifications.CANAL -> Intent(Settings.ACTION_CHANNEL_NOTIFICATION_SETTINGS)
        .putExtra(Settings.EXTRA_APP_PACKAGE, packageName)
        .putExtra(Settings.EXTRA_CHANNEL_ID, NotificationHelper.CANAL_PROCHES)
    else -> Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
        .putExtra(Settings.EXTRA_APP_PACKAGE, packageName)
}

/** Page d'informations de l'application, présente sur toutes les versions d'Android. */
fun Context.intentDetailsApplication(): Intent =
    Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", packageName, null))
