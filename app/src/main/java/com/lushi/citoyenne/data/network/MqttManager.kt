package com.lushi.citoyenne.data.network

import android.content.Context
import android.util.Log
import androidx.lifecycle.LiveData
import androidx.lifecycle.MutableLiveData
import com.google.gson.Gson
import com.lushi.citoyenne.data.model.NotificationCitoyen
import com.lushi.citoyenne.data.model.PositionSecouriste
import com.lushi.citoyenne.data.model.ProcheAlerteNotif
import com.lushi.citoyenne.util.NotificationHelper
import org.eclipse.paho.client.mqttv3.IMqttDeliveryToken
import org.eclipse.paho.client.mqttv3.MqttAsyncClient
import org.eclipse.paho.client.mqttv3.MqttCallbackExtended
import org.eclipse.paho.client.mqttv3.MqttConnectOptions
import org.eclipse.paho.client.mqttv3.MqttException
import org.eclipse.paho.client.mqttv3.MqttMessage
import org.eclipse.paho.client.mqttv3.persist.MemoryPersistence

/**
 * Client MQTT du citoyen. S'abonne à `notifications/citoyen/{userId}` (QoS 1)
 * pour recevoir en temps réel les changements de statut de ses alertes
 * (prise en charge, en route, sur place, clôture…).
 *
 * On utilise le client Paho « pur » ([MqttAsyncClient]) plutôt que
 * `MqttAndroidClient` : ce dernier (paho.android.service 1.1.1) plante sur
 * Android 12+ à cause d'un PendingIntent sans FLAG_IMMUTABLE.
 *
 * Singleton : une seule connexion partagée tant que le citoyen est connecté.
 */
object MqttManager {

    private const val TAG = "MqttManager"
    private val gson = Gson()
    private val PRIS_EN_CHARGE = setOf("en_cours", "en_route", "sur_place")

    private var client: MqttAsyncClient? = null
    private var userId: String? = null
    /** Topic de position du secouriste suivi (null si aucun suivi en cours). */
    private var secouristeTopic: String? = null
    /** Contexte applicatif, pour poster les notifications système (alertes des proches). */
    private var appContext: Context? = null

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
    private fun topicPositionSecouriste(uid: String) = "secouristes/position/$uid"
    private fun topicProchesAlerte(uid: String) = "proches/alerte/$uid"

    /**
     * Ouvre la connexion et s'abonne au topic du citoyen. Idempotent :
     * un appel répété pour le même utilisateur déjà connecté ne fait rien.
     */
    fun connecter(context: Context, uid: String) {
        appContext = context.applicationContext
        if (client?.isConnected == true && userId == uid) return

        // Changement d'utilisateur (ou reconnexion propre) : on repart à zéro.
        deconnecter()
        userId = uid

        // clientId STABLE (sans horodatage) : indispensable pour que le broker
        // reprenne la session persistante et délivre les messages QoS 1 mis en
        // file pendant une coupure réseau. Un utilisateur = une connexion vive.
        val clientId = "citoyen-$uid"
        val nouveau = try {
            MqttAsyncClient(ApiClient.BROKER_URL, clientId, MemoryPersistence())
        } catch (e: MqttException) {
            Log.e(TAG, "Création du client MQTT impossible", e)
            return
        }

        nouveau.setCallback(object : MqttCallbackExtended {
            override fun connectComplete(reconnect: Boolean, serverURI: String?) {
                _connecte.postValue(true)
                sAbonner(uid)
                // Rétablir un éventuel suivi de secouriste (reconnexion, ou abonnement
                // demandé avant que la connexion ne soit établie).
                secouristeTopic?.let { reAbonnerSecouriste(it) }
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
                        topic.startsWith("secouristes/position/") -> {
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
                    Log.e(TAG, "Message MQTT illisible ($topic) : $charge", e)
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
            // Authentification requise par les brokers en ligne (HiveMQ Cloud).
            // Vide en local Mosquitto : on n'ajoute rien dans ce cas.
            if (ApiClient.MQTT_USER.isNotEmpty()) {
                userName = ApiClient.MQTT_USER
                password = ApiClient.MQTT_PASS.toCharArray()
            }
        }

        client = nouveau
        try {
            nouveau.connect(options)
        } catch (e: MqttException) {
            Log.e(TAG, "Connexion au broker impossible (${ApiClient.BROKER_URL})", e)
            _connecte.postValue(false)
        }
    }

    private fun sAbonner(uid: String) {
        try {
            client?.subscribe(topic(uid), 1)
            // Alertes des proches (QoS 2, comme la publication backend).
            client?.subscribe(topicProchesAlerte(uid), 2)
        } catch (e: MqttException) {
            Log.e(TAG, "Abonnement au topic impossible", e)
        }
    }

    /**
     * À chaque notification : si l'alerte est prise en charge, on suit le secouriste
     * assigné (position initiale + abonnement à son topic de position). À la clôture
     * ou l'annulation, on arrête le suivi.
     */
    private fun gererSuiviSecouriste(notif: NotificationCitoyen) {
        val sec = notif.secouriste
        if (sec != null && notif.statut in PRIS_EN_CHARGE) {
            // Position connue à l'instant t (avant les mises à jour live du topic).
            if (sec.latitude != null && sec.longitude != null) {
                _positionSecouriste.postValue(
                    PositionSecouriste(sec.id, sec.latitude, sec.longitude, notif.timestamp)
                )
            }
            sAbonnerSecouriste(sec.id)
        } else if (notif.statut == "cloture" || notif.statut == "annulee") {
            seDesabonnerSecouriste()
            _positionSecouriste.postValue(null)
        }
    }

    private fun sAbonnerSecouriste(secUserId: String) {
        val nouveau = topicPositionSecouriste(secUserId)
        if (secouristeTopic == nouveau) return // déjà suivi
        seDesabonnerSecouriste()
        // On mémorise le topic AVANT de tenter l'abonnement : si la connexion n'est pas
        // encore prête, connectComplete le réabonnera.
        secouristeTopic = nouveau
        reAbonnerSecouriste(nouveau)
    }

    private fun reAbonnerSecouriste(topicPosition: String) {
        try {
            client?.subscribe(topicPosition, 0) // QoS 0 — flux de position fréquent
        } catch (e: MqttException) {
            Log.e(TAG, "Abonnement position secouriste impossible", e)
        }
    }

    /** Efface l'alerte d'un proche affichée (fermeture de la bannière sur la carte). */
    fun effacerProcheAlerte() {
        _procheAlerte.postValue(null)
    }

    /**
     * Reprend le suivi d'un secouriste à partir de données récupérées hors MQTT
     * (ex. restauration de l'alerte active au lancement via mes-alertes). Repousse la
     * notification (bannières/bouton appel) et s'abonne au topic de position.
     */
    fun restaurerSuivi(notif: NotificationCitoyen) {
        _notification.postValue(notif)
        gererSuiviSecouriste(notif)
    }

    private fun seDesabonnerSecouriste() {
        val t = secouristeTopic ?: return
        try {
            client?.unsubscribe(t)
        } catch (e: MqttException) {
            Log.w(TAG, "Désabonnement position secouriste non propre", e)
        }
        secouristeTopic = null
    }

    /** Ferme la connexion (déconnexion utilisateur, ou avant un changement de compte). */
    fun deconnecter() {
        val actuel = client ?: return
        try {
            if (actuel.isConnected) actuel.disconnect()
            actuel.close()
        } catch (e: MqttException) {
            Log.w(TAG, "Fermeture MQTT non propre", e)
        }
        client = null
        userId = null
        secouristeTopic = null
        _connecte.postValue(false)
        _positionSecouriste.postValue(null)
    }
}
