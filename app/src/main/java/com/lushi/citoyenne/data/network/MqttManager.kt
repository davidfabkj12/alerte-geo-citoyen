package com.lushi.citoyenne.data.network

import android.content.Context
import android.os.Handler
import android.os.Looper
import android.util.Log
import androidx.lifecycle.LiveData
import androidx.lifecycle.MutableLiveData
import com.google.gson.Gson
import com.lushi.citoyenne.data.model.MqttIdentifiants
import com.lushi.citoyenne.data.model.NotificationCitoyen
import com.lushi.citoyenne.data.model.PositionSecouriste
import com.lushi.citoyenne.data.model.ProcheAlerteNotif
import com.lushi.citoyenne.util.NotificationHelper
import org.eclipse.paho.client.mqttv3.IMqttActionListener
import org.eclipse.paho.client.mqttv3.IMqttDeliveryToken
import org.eclipse.paho.client.mqttv3.IMqttToken
import org.eclipse.paho.client.mqttv3.MqttAsyncClient
import org.eclipse.paho.client.mqttv3.MqttCallbackExtended
import org.eclipse.paho.client.mqttv3.MqttConnectOptions
import org.eclipse.paho.client.mqttv3.MqttException
import org.eclipse.paho.client.mqttv3.MqttMessage
import org.eclipse.paho.client.mqttv3.persist.MemoryPersistence

/**
 * Client MQTT du citoyen. Avec ses identifiants personnels, il ne peut lire que
 * ses propres topics :
 * - `notifications/citoyen/{userId}` (QoS 1) : statut de ses alertes (prise en
 *   charge, en route, sur place, clôture…) et escalade « aucun secouriste » ;
 * - `suivi/citoyen/{userId}` (QoS 0) : position du secouriste qui intervient pour
 *   lui (le backend ne la diffuse qu'à lui, et seulement pendant l'intervention) ;
 * - `proches/alerte/{userId}` (QoS 2) : alerte déclenchée par un proche.
 *
 * On utilise le client Paho « pur » ([MqttAsyncClient]) plutôt que
 * `MqttAndroidClient` : ce dernier (paho.android.service 1.1.1) plante sur
 * Android 12+ à cause d'un PendingIntent sans FLAG_IMMUTABLE.
 *
 * Singleton : une seule connexion partagée tant que le citoyen est connecté.
 */
object MqttManager {

    private const val TAG = "MqttManager"
    private const val DELAI_RELANCE_INITIAL_MS = 2_000L
    private const val DELAI_RELANCE_MAX_MS = 60_000L

    private val gson = Gson()
    private val PRIS_EN_CHARGE = setOf("en_cours", "en_route", "sur_place")

    private var client: MqttAsyncClient? = null
    private var userId: String? = null
    /** Contexte applicatif, pour poster les notifications système (alertes des proches). */
    private var appContext: Context? = null

    // Paho ne se reconnecte tout seul qu'APRÈS une première connexion réussie : si le
    // broker est injoignable au lancement (réseau absent, coupure), on réessaie nous-
    // mêmes, avec un délai qui double jusqu'à 1 min.
    private val relance = Handler(Looper.getMainLooper())
    private var delaiRelanceMs = DELAI_RELANCE_INITIAL_MS
    private var optionsCourantes: MqttConnectOptions? = null
    // Une première connexion a réussi : Paho gère alors lui-même les reconnexions.
    private var dejaConnecte = false

    private val _connecte = MutableLiveData(false)
    /** true tant que la connexion au broker est établie. */
    val connecte: LiveData<Boolean> = _connecte

    private val _notification = MutableLiveData<NotificationCitoyen?>()
    /** Dernière notification reçue (null au démarrage). */
    val notification: LiveData<NotificationCitoyen?> = _notification

    private val _positionSecouriste = MutableLiveData<PositionSecouriste?>()
    /** Position temps réel du secouriste assigné (null tant qu'aucun suivi). */
    val positionSecouriste: LiveData<PositionSecouriste?> = _positionSecouriste

    private val _procheAlerte = MutableLiveData<ProcheAlerteNotif?>()
    /** Dernière alerte déclenchée par un proche (null au démarrage). */
    val procheAlerte: LiveData<ProcheAlerteNotif?> = _procheAlerte

    private fun topic(uid: String) = "notifications/citoyen/$uid"
    private fun topicSuivi(uid: String) = "suivi/citoyen/$uid"
    private fun topicProchesAlerte(uid: String) = "proches/alerte/$uid"

    /**
     * Ouvre la connexion et s'abonne aux topics du citoyen. Idempotent : un appel
     * répété pour le même utilisateur déjà connecté ne fait rien.
     *
     * [identifiants] : compte MQTT personnel (reçu au login). null : repli sur les
     * identifiants partagés de la configuration (broker en ligne à compte unique).
     */
    fun connecter(context: Context, uid: String, identifiants: MqttIdentifiants?) {
        appContext = context.applicationContext
        if (client?.isConnected == true && userId == uid) return

        // Changement d'utilisateur (ou reconnexion propre) : on repart à zéro.
        deconnecter()
        userId = uid

        // clientId STABLE (sans horodatage) : indispensable pour que le broker
        // reprenne la session persistante et délivre les messages QoS 1 mis en
        // file pendant une coupure réseau. (Le broker du projet impose de toute
        // façon le nom d'utilisateur comme clientId.)
        val clientId = "citoyen-$uid"
        val nouveau = try {
            MqttAsyncClient(ApiClient.BROKER_URL, clientId, MemoryPersistence())
        } catch (e: MqttException) {
            Log.e(TAG, "Création du client MQTT impossible", e)
            return
        }

        nouveau.setCallback(object : MqttCallbackExtended {
            override fun connectComplete(reconnect: Boolean, serverURI: String?) {
                dejaConnecte = true
                _connecte.postValue(true)
                sAbonner(uid)
            }

            override fun connectionLost(cause: Throwable?) {
                Log.w(TAG, "Connexion MQTT perdue", cause)
                _connecte.postValue(false)
            }

            override fun messageArrived(topic: String?, message: MqttMessage?) {
                val charge = message?.payload?.toString(Charsets.UTF_8) ?: return
                try {
                    when {
                        topic == null -> return
                        topic.startsWith("suivi/citoyen/") -> {
                            val pos = gson.fromJson(charge, PositionSecouriste::class.java)
                            if (pos != null) _positionSecouriste.postValue(pos)
                        }
                        topic.startsWith("proches/alerte/") -> {
                            val pa = gson.fromJson(charge, ProcheAlerteNotif::class.java)
                            if (pa != null) {
                                _procheAlerte.postValue(pa)
                                // Notification système (fonctionne aussi app en arrière-plan
                                // tant que le process et la connexion MQTT vivent).
                                appContext?.let { NotificationHelper.notifierProcheAlerte(it, pa) }
                            }
                        }
                        else -> {
                            val notif = gson.fromJson(charge, NotificationCitoyen::class.java)
                            if (notif != null) {
                                _notification.postValue(notif)
                                gererSuiviSecouriste(notif)
                            }
                        }
                    }
                } catch (e: Exception) {
                    Log.e(TAG, "Message MQTT illisible ($topic)", e)
                }
            }

            override fun deliveryComplete(token: IMqttDeliveryToken?) { /* non utilisé */ }
        })

        val options = MqttConnectOptions().apply {
            // Session persistante : le broker conserve l'abonnement et met en
            // file les messages QoS 1 émis pendant une déconnexion temporaire,
            // puis les délivre à la reconnexion (résilience aux coupures réseau).
            isCleanSession = false
            isAutomaticReconnect = true
            connectionTimeout = 10
            keepAliveInterval = 30
            val user = identifiants?.username ?: ApiClient.MQTT_USER
            val pass = identifiants?.password ?: ApiClient.MQTT_PASS
            if (user.isNotEmpty()) {
                userName = user
                password = pass.toCharArray()
            }
        }

        client = nouveau
        optionsCourantes = options
        dejaConnecte = false
        delaiRelanceMs = DELAI_RELANCE_INITIAL_MS
        tenterConnexion(nouveau, options)
    }

    /**
     * Le réseau vient de revenir : reconnexion IMMÉDIATE, au lieu d'attendre le
     * prochain essai programmé (jusqu'à 1 min ici, 2 min dans Paho). Sur un réseau
     * qui coupe souvent, c'est autant de temps gagné pour recevoir les mises à jour.
     */
    fun reseauRetabli() {
        val c = client ?: return
        val options = optionsCourantes ?: return
        if (c.isConnected) return
        relance.removeCallbacksAndMessages(null)
        delaiRelanceMs = DELAI_RELANCE_INITIAL_MS
        if (dejaConnecte) {
            try {
                c.reconnect()
            } catch (e: MqttException) {
                // Reconnexion déjà en cours côté Paho : rien à faire.
            }
        } else {
            tenterConnexion(c, options)
        }
    }

    private fun tenterConnexion(c: MqttAsyncClient, options: MqttConnectOptions) {
        try {
            c.connect(options, null, object : IMqttActionListener {
                override fun onSuccess(asyncActionToken: IMqttToken?) {
                    delaiRelanceMs = DELAI_RELANCE_INITIAL_MS
                }

                override fun onFailure(asyncActionToken: IMqttToken?, exception: Throwable?) {
                    Log.w(TAG, "Connexion au broker impossible (${ApiClient.BROKER_URL})", exception)
                    _connecte.postValue(false)
                    planifierRelance(c, options)
                }
            })
        } catch (e: MqttException) {
            Log.e(TAG, "Connexion au broker impossible (${ApiClient.BROKER_URL})", e)
            planifierRelance(c, options)
        }
    }

    private fun planifierRelance(c: MqttAsyncClient, options: MqttConnectOptions) {
        val delai = delaiRelanceMs
        delaiRelanceMs = (delaiRelanceMs * 2).coerceAtMost(DELAI_RELANCE_MAX_MS)
        relance.postDelayed({
            // Toujours le client courant, et pas déjà reconnecté entre-temps.
            if (client === c && !c.isConnected) tenterConnexion(c, options)
        }, delai)
    }

    private fun sAbonner(uid: String) {
        try {
            client?.subscribe(topic(uid), 1)
            // Position du secouriste qui intervient (QoS 0 — flux fréquent).
            client?.subscribe(topicSuivi(uid), 0)
            // Alertes des proches (QoS 2, comme la publication backend).
            client?.subscribe(topicProchesAlerte(uid), 2)
        } catch (e: MqttException) {
            Log.e(TAG, "Abonnement au topic impossible", e)
        }
    }

    /**
     * À chaque notification : si l'alerte est prise en charge, on affiche la
     * position connue du secouriste (les mises à jour arrivent ensuite sur
     * `suivi/citoyen/{userId}`). À la clôture ou l'annulation, on efface le suivi.
     */
    private fun gererSuiviSecouriste(notif: NotificationCitoyen) {
        val sec = notif.secouriste
        if (sec != null && notif.statut in PRIS_EN_CHARGE) {
            if (sec.latitude != null && sec.longitude != null) {
                _positionSecouriste.postValue(
                    PositionSecouriste(sec.id, sec.latitude, sec.longitude, notif.timestamp)
                )
            }
        } else if (notif.statut == "cloture" || notif.statut == "annulee") {
            _positionSecouriste.postValue(null)
        }
    }

    /** Efface l'alerte d'un proche affichée (fermeture de la bannière sur la carte). */
    fun effacerProcheAlerte() {
        _procheAlerte.postValue(null)
    }

    /**
     * Reprend le suivi d'un secouriste à partir de données récupérées hors MQTT
     * (ex. restauration de l'alerte active au lancement via mes-alertes). Repousse la
     * notification (bannières/bouton appel) et la position connue.
     */
    fun restaurerSuivi(notif: NotificationCitoyen) {
        _notification.postValue(notif)
        gererSuiviSecouriste(notif)
    }

    /** Ferme la connexion (déconnexion utilisateur, ou avant un changement de compte). */
    fun deconnecter() {
        relance.removeCallbacksAndMessages(null)
        val actuel = client ?: return
        client = null
        optionsCourantes = null
        try {
            if (actuel.isConnected) actuel.disconnect()
            actuel.close()
        } catch (e: MqttException) {
            Log.w(TAG, "Fermeture MQTT non propre", e)
        }
        userId = null
        _connecte.postValue(false)
        _positionSecouriste.postValue(null)
    }
}
