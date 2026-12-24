package com.lushi.citoyenne

import okhttp3.mockwebserver.Dispatcher
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okhttp3.mockwebserver.RecordedRequest
import java.net.InetAddress
import java.util.concurrent.CopyOnWriteArrayList
import kotlin.concurrent.thread

/**
 * Serveur HTTP simulé, dans l'appareil de test, qui remplace l'API pendant les tests
 * instrumentés. Il refuse tout SOS (409) : l'application affiche une erreur sans relancer
 * l'envoi plus tard. Une panne (5xx) laisserait un SOS en attente sur l'appareil, envoyé
 * ensuite à la vraie API. Toute autre requête reçoit 503. Les requêtes reçues
 * sont gardées pour les vérifications.
 */
object ServeurSimule {

    @Volatile var reponse: ((RecordedRequest) -> MockResponse?)? = null
    private val serveur = MockWebServer()
    private val recues = CopyOnWriteArrayList<String>()

    /** Adresse de base de l'API simulée, au format attendu par Retrofit. */
    lateinit var url: String
        private set

    fun demarrer() {
        serveur.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse {
                recues += "${request.method} ${request.path}"
                reponse?.invoke(request)?.let { return it }
                return MockResponse()
                    .setResponseCode(if (request.method == "POST" && request.path == "/api/alertes") 409 else 503)
                    .setHeader("Content-Type", "application/json")
                    .setBody("""{"success":false,"message":"Serveur simulé des tests"}""")
            }
        }
        // Ouverture du port hors du thread principal, où tourne le lanceur de tests.
        // Adresse de bouclage explicite : « localhost » ne se résout pas sur certaines
        // images (API 37). Un échec est relancé ici pour qu'aucun test ne tourne.
        var echec: Throwable? = null
        thread {
            try {
                serveur.start(InetAddress.getByAddress(byteArrayOf(127, 0, 0, 1)), 0)
            } catch (e: Throwable) {
                echec = e
            }
        }.join()
        echec?.let { throw IllegalStateException("Serveur simulé indisponible", it) }
        url = "http://127.0.0.1:${serveur.port}/api/"
    }

    /** Requêtes reçues depuis le dernier [oublier], sous la forme « POST /api/alertes ». */
    fun requetes(): List<String> = recues.toList()

    fun oublier() = recues.clear()
}
