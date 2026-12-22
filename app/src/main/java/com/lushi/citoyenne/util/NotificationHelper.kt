package com.lushi.citoyenne.util

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import android.view.accessibility.AccessibilityManager
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.ProcessLifecycleOwner
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.lushi.citoyenne.MainActivity
import com.lushi.citoyenne.R
import com.lushi.citoyenne.data.model.ProcheAlerteNotif

/**
 * Notifications système. Pour l'instant : alerte déclenchée par un proche
 * (canal haute priorité, heads-up). Le tap ouvre l'app.
 */
object NotificationHelper {

    const val CANAL_PROCHES = "proches_alertes"
    private const val ID_NOTIF_SOS = 7101

    private fun creerCanal(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val manager = context.getSystemService(NotificationManager::class.java) ?: return
        if (manager.getNotificationChannel(CANAL_PROCHES) != null) return
        val canal = NotificationChannel(
            CANAL_PROCHES,
            context.getString(R.string.canal_proches_nom),
            NotificationManager.IMPORTANCE_HIGH
        ).apply {
            description = context.getString(R.string.canal_proches_desc)
            enableVibration(true)
        }
        manager.createNotificationChannel(canal)
    }

    /** Le SOS mis en attente (pas de réseau) vient d'être reçu par le serveur. */
    fun notifierSosEnvoye(context: Context) {
        // Ne pas couvrir la lecture du statut à l’écran avec la sonnerie.
        val lecture = context.getSystemService(AccessibilityManager::class.java)?.isTouchExplorationEnabled == true
        val premierPlan = ProcessLifecycleOwner.get().lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)
        notifierSos(context, context.getString(R.string.sos_envoye_titre),
            context.getString(R.string.sos_envoye_texte), silencieux = lecture && premierPlan)
    }

    /** Le SOS en attente a été refusé par le serveur (ex. une autre alerte est déjà active). */
    fun notifierSosEchec(context: Context, message: String) =
        notifierSos(context, context.getString(R.string.sos_echec_titre), message)

    private fun notifierSos(context: Context, titre: String, texte: String, silencieux: Boolean = false) {
        creerCanal(context)
        val pending = PendingIntent.getActivity(
            context, ID_NOTIF_SOS,
            Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val notification = NotificationCompat.Builder(context, CANAL_PROCHES)
            .setSmallIcon(R.drawable.ic_notif_alerte)
            .setSilent(silencieux)
            .setContentTitle(titre)
            .setContentText(texte)
            .setStyle(NotificationCompat.BigTextStyle().bigText(texte))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .setContentIntent(pending)
            .build()
        try {
            NotificationManagerCompat.from(context).notify(ID_NOTIF_SOS, notification)
        } catch (_: SecurityException) {
            // Notifications refusées : l'écran d'alerte affiche le résultat à la réouverture.
        }
    }

    /** Affiche une notification « un proche a déclenché une alerte ». */
    fun notifierProcheAlerte(context: Context, notif: ProcheAlerteNotif) {
        creerCanal(context)

        val nom = listOfNotNull(notif.prenom, notif.nom)
            .joinToString(" ")
            .ifBlank { context.getString(R.string.proche_alerte_defaut) }
        val type = libelleType(context, notif.type)
        val titre = context.getString(R.string.proche_alerte_titre, nom)
        val texte = context.getString(R.string.proche_alerte_texte, type)

        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(MainActivity.EXTRA_OUVRIR_CARTE, true)
        }
        val pending = PendingIntent.getActivity(
            context,
            notif.alerte_id.hashCode(),
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val notification = NotificationCompat.Builder(context, CANAL_PROCHES)
            .setSmallIcon(R.drawable.ic_notif_alerte)
            .setColor(ContextCompat.getColor(context, R.color.red_primary))
            .setContentTitle(titre)
            .setContentText(texte)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_MESSAGE)
            .setAutoCancel(true)
            .setContentIntent(pending)
            .build()

        // Sans la permission POST_NOTIFICATIONS (Android 13+), notify() est ignoré sans planter.
        try {
            NotificationManagerCompat.from(context)
                .notify(notif.alerte_id.hashCode(), notification)
        } catch (_: SecurityException) {
            // Permission refusée : on n'affiche pas, mais l'app reste fonctionnelle.
        }
    }

    private fun libelleType(context: Context, type: String?): String = context.getString(
        when (type) {
            "medical"  -> R.string.incident_medical
            "securite" -> R.string.incident_securite
            "incendie" -> R.string.incident_incendie
            "accident" -> R.string.incident_accident
            else       -> R.string.incident_autre
        }
    )
}
