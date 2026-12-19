package com.lushi.citoyenne.envoi

import android.content.Context
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.lushi.citoyenne.data.local.SosEnAttenteLocal
import com.lushi.citoyenne.data.local.TokenManager
import com.lushi.citoyenne.data.network.ApiClient
import com.lushi.citoyenne.data.network.ApiService
import com.lushi.citoyenne.data.repository.AlerteRepository
import com.lushi.citoyenne.data.repository.AuthResult
import com.lushi.citoyenne.util.NotificationHelper
import java.util.concurrent.TimeUnit

/** Programme l'envoi différé du SOS en attente. Interface pour pouvoir tester le ViewModel. */
interface PlanificateurSos {
    fun planifier()
    fun annuler()
}

/**
 * Envoi différé du SOS par WorkManager : la tâche ne s'exécute que lorsqu'une
 * connexion est disponible, survit à la fermeture de l'app et au redémarrage du
 * téléphone, et se répète (délai croissant) tant que le réseau échoue.
 */
class PlanificateurSosWorkManager(context: Context) : PlanificateurSos {
    private val workManager = WorkManager.getInstance(context.applicationContext)

    override fun planifier() {
        val requete = OneTimeWorkRequestBuilder<EnvoiSosWorker>()
            .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
            .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 10, TimeUnit.SECONDS)
            .build()
        // KEEP : un envoi déjà programmé n'est pas dupliqué.
        workManager.enqueueUniqueWork(NOM_TACHE, ExistingWorkPolicy.KEEP, requete)
    }

    override fun annuler() {
        workManager.cancelUniqueWork(NOM_TACHE)
    }

    companion object {
        const val NOM_TACHE = "envoi_sos"
    }
}

class EnvoiSosWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result {
        val tokenManager = TokenManager(applicationContext)
        val store = SosEnAttenteLocal(tokenManager)
        val sos = store.lire() ?: return Result.success() // annulé entre-temps

        val repository = AlerteRepository(ApiClient.retrofit.create(ApiService::class.java), tokenManager)
        return when (val r = repository.creerAlerte(
            latitude = sos.latitude,
            longitude = sos.longitude,
            typeIncident = sos.typeIncident,
            description = sos.description,
            cleClient = sos.cle,
            declencheeAt = sos.declencheeAt,
            precisionM = sos.precisionM,
            positionAt = sos.positionAt
        )) {
            is AuthResult.Success -> {
                store.effacer()
                NotificationHelper.notifierSosEnvoye(applicationContext)
                Result.success()
            }
            is AuthResult.Error -> if (r.reseau) {
                Result.retry() // toujours pas de réseau utilisable : nouvel essai plus tard
            } else {
                // Refus du serveur (session expirée, autre alerte déjà active…) :
                // inutile de réessayer, on prévient le citoyen.
                store.effacer()
                store.noterRefus(r.message)
                NotificationHelper.notifierSosEchec(applicationContext, r.message)
                Result.failure()
            }
        }
    }
}
