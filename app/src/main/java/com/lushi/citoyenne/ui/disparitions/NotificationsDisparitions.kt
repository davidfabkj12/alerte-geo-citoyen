package com.lushi.citoyenne.ui.disparitions

import android.Manifest
import android.app.*
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import androidx.lifecycle.MutableLiveData
import androidx.work.*
import com.google.android.gms.tasks.Tasks
import com.google.firebase.FirebaseApp
import com.google.firebase.messaging.FirebaseMessaging
import com.google.firebase.messaging.FirebaseMessagingService
import com.google.firebase.messaging.RemoteMessage
import com.lushi.citoyenne.MainActivity
import com.lushi.citoyenne.R
import com.lushi.citoyenne.data.local.TokenManager
import com.lushi.citoyenne.data.network.ApiClient
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import retrofit2.HttpException
import java.util.concurrent.TimeUnit

private const val CANAL = "disparitions"
private const val NUMERO = 7401
private const val CLE = "disparition_id"
private val identifiant = Regex("[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}")

object NotificationsDisparitions {
    val changement = MutableLiveData<String>()

    fun disponible(ctx: Context) = System.getProperty(ApiClient.PROPRIETE_URL_TEST) == null &&
        FirebaseApp.getApps(ctx).any { it.name == FirebaseApp.DEFAULT_APP_NAME }

    fun synchroniser(ctx: Context, effacer: Boolean = false) {
        if (effacer) reconcilier(ctx, emptySet())
        if (disponible(ctx)) planifier(ctx, null)
    }

    fun reconcilier(ctx: Context, actives: Set<String>) {
        val manager = ctx.getSystemService(NotificationManager::class.java)
        manager.activeNotifications.filter { it.id == NUMERO && it.tag !in actives }
            .forEach { manager.cancel(it.tag, NUMERO) }
    }

    fun planifier(ctx: Context, id: String?) {
        val demande = OneTimeWorkRequestBuilder<SynchronisationDisparitions>()
            .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
            .setInputData(workDataOf(CLE to id))
            .build()
        WorkManager.getInstance(ctx).enqueueUniqueWork("disparitions-" + (id ?: "ville"),
            if (id == null) ExistingWorkPolicy.APPEND_OR_REPLACE else ExistingWorkPolicy.REPLACE, demande)
    }
}

class MessagesDisparitions : FirebaseMessagingService() {
    override fun onNewToken(token: String) = NotificationsDisparitions.synchroniser(this)

    override fun onMessageReceived(message: RemoteMessage) {
        val id = message.data[CLE]?.takeIf(identifiant::matches) ?: return
        when (message.data["evenement"]) {
            "retiree" -> {
                WorkManager.getInstance(this).cancelUniqueWork("disparitions-" + id)
                getSystemService(NotificationManager::class.java).cancel(id, NUMERO)
                NotificationsDisparitions.changement.postValue(id)
            }
            "nouvelle" -> NotificationsDisparitions.planifier(this, id)
        }
    }
}

class SynchronisationDisparitions(ctx: Context, params: WorkerParameters) : CoroutineWorker(ctx, params) {
    override suspend fun doWork(): Result = withContext(Dispatchers.IO) {
        val ctx = applicationContext
        if (!NotificationsDisparitions.disponible(ctx)) return@withContext Result.success()
        val session = TokenManager(ctx)
        val api = DisparitionsApi.ouvrir(ctx)
        val id = inputData.getString(CLE)
        val manager = ctx.getSystemService(NotificationManager::class.java)
        try {
            if (id == null) {
                val prefs = ctx.getSharedPreferences("sujets_fcm", Context.MODE_PRIVATE)
                val ancien = prefs.getString("ville", null)
                val ville = if (session.isLoggedIn()) api.profil().data.ville_id else null
                val fcm = FirebaseMessaging.getInstance()
                if (ancien != null && ancien != ville) {
                    Tasks.await(fcm.unsubscribeFromTopic("ville_" + ancien), 45, TimeUnit.SECONDS)
                    prefs.edit().remove("ville").commit()
                }
                if (ville != null && identifiant.matches(ville)) {
                    prefs.edit().putString("ville", ville).commit()
                    Tasks.await(fcm.subscribeToTopic("ville_" + ville), 45, TimeUnit.SECONDS)
                }
            } else if (session.isLoggedIn()) {
                val uid = session.getUserId() ?: return@withContext Result.success()
                // Un sujet FCM ne confère aucun droit sur la fiche.
                val fiche = api.fiche(id).data
                if (isStopped || uid != session.getUserId() || !session.isLoggedIn()) return@withContext Result.success()
                NotificationsDisparitions.changement.postValue(id)
                if (Build.VERSION.SDK_INT >= 26) manager.createNotificationChannel(
                    NotificationChannel(CANAL, "Disparitions", NotificationManager.IMPORTANCE_HIGH))
                if (ContextCompat.checkSelfPermission(ctx, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED) {
                    val ouvrir = Intent(ctx, MainActivity::class.java).putExtra(CANAL, true)
                        .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
                    val notification = NotificationCompat.Builder(ctx, CANAL)
                        .setSmallIcon(R.drawable.ic_notif_alerte)
                        .setContentTitle("Disparition dans votre ville")
                        .setContentText(if (fiche.statut == "non_verifiee") "Signalement non encore vérifié" else "Consultez les signalements validés")
                        .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
                        .setAutoCancel(true).setContentIntent(PendingIntent.getActivity(ctx, NUMERO, ouvrir,
                            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)).build()
                    manager.notify(id, NUMERO, notification)
                }
            }
            Result.success()
        } catch (e: HttpException) {
            if (e.code() in listOf(401,403,404)) {
                if (id != null) manager.cancel(id, NUMERO)
                Result.success()
            } else Result.retry()
        } catch (e: java.util.concurrent.CancellationException) {
            throw e
        } catch (_: Exception) {
            Result.retry()
        }
    }
}
