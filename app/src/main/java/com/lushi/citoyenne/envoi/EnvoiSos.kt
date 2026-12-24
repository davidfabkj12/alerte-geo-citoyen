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
import com.lushi.citoyenne.data.local.SosEnAttente
import com.lushi.citoyenne.data.local.SosEnAttenteLocal
import com.lushi.citoyenne.data.local.TokenManager
import com.lushi.citoyenne.data.model.AlerteData
import com.lushi.citoyenne.data.network.ApiClient
import com.lushi.citoyenne.data.network.ApiService
import com.lushi.citoyenne.data.repository.AlerteRepository
import com.lushi.citoyenne.data.repository.AuthResult
import com.lushi.citoyenne.util.DateUtils
import com.lushi.citoyenne.util.NotificationHelper
import kotlinx.coroutines.delay
import java.util.concurrent.TimeUnit

/** Programme l'envoi différé du SOS en attente. Interface pour pouvoir tester le ViewModel. */
interface PlanificateurSos {
    fun planifier()
    fun annuler()
}

/**
 * Envoi différé du SOS par WorkManager : la tâche ne s'exécute que lorsqu'une
 * connexion est disponible, survit à la fermeture de l'app et au redémarrage du
 * téléphone, et se répète tant que le réseau échoue : toutes les quelques secondes
 * au début (voir [InsistanceSos]), puis avec un délai croissant.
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

/**
 * Renvoie le SOS à intervalle court tant que rien ne répond, au lieu de laisser
 * WorkManager espacer les essais (10 s, 20 s, 40 s…) pendant que quelqu'un attend.
 *
 * Seul un échec SANS réponse est retenté ainsi. Dès que le serveur répond, même par
 * une panne, on rend la main : il limite le nombre d'envois par compte, et insister
 * épuiserait cette limite.
 */
class InsistanceSos(
    private val lire: () -> SosEnAttente?,
    private val envoyer: suspend (SosEnAttente) -> AuthResult<AlerteData>,
    private val maintenant: () -> Long = System::currentTimeMillis
) {
    /** Dernier résultat obtenu, ou null si le SOS a été annulé entre-temps. */
    suspend fun executer(): AuthResult<AlerteData>? {
        val debut = maintenant()
        while (true) {
            val sos = lire() ?: return null
            val resultat = envoyer(sos)
            val sansReponse = resultat is AuthResult.Error && resultat.reseau && resultat.codeHttp == null
            val declenche = DateUtils.msDepuisIso(sos.declencheeAt) ?: debut
            if (!sansReponse || maintenant() - declenche >= DUREE_INSISTANCE_MS ||
                maintenant() - debut >= DUREE_EXECUTION_MS) return resultat
            delay(PAUSE_MS)
        }
    }

    companion object {
        const val PAUSE_MS = 3_000L
        /** Au-delà, les essais s'espacent pour ménager la batterie. */
        const val DUREE_INSISTANCE_MS = 30 * 60_000L
        /** Android arrête une tâche après 10 minutes : on s'arrête avant, elle est aussitôt reprogrammée. */
        const val DUREE_EXECUTION_MS = 8 * 60_000L
    }
}

class EnvoiSosWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result {
        val tokenManager = TokenManager(applicationContext)
        val store = SosEnAttenteLocal(tokenManager)
        val repository = AlerteRepository(ApiClient.retrofit.create(ApiService::class.java), tokenManager)
        val insistance = InsistanceSos(store::lire, { sos ->
            repository.creerAlerte(
                latitude = sos.latitude,
                longitude = sos.longitude,
                typeIncident = sos.typeIncident,
                description = sos.description,
                cleClient = sos.cle,
                declencheeAt = sos.declencheeAt,
                precisionM = sos.precisionM,
                positionAt = sos.positionAt
            )
        })
        return when (val r = insistance.executer()) {
            null -> Result.success() // annulé entre-temps
            is AuthResult.Success -> {
                store.effacer()
                NotificationHelper.notifierSosEnvoye(applicationContext)
                Result.success()
            }
            is AuthResult.Error -> if (r.reseau || r.codeHttp == TROP_D_ENVOIS) {
                Result.retry() // réseau inutilisable, panne ou trop d'envois : nouvel essai plus tard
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

    private companion object {
        /** Limite d'envois du serveur atteinte : passager, le SOS ne doit pas être effacé. */
        const val TROP_D_ENVOIS = 429
    }
}
