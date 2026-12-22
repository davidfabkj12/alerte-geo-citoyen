package com.lushi.citoyenne.ui.disparitions

import okhttp3.Request
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okhttp3.mockwebserver.SocketPolicy
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * Le serveur ferme les connexions inactives (5 s pour Node). Le client du module ne refait jamais
 * une requête échouée : il ne doit donc jamais réutiliser une connexion que le serveur a fermée.
 */
class ConnexionDisparitionsTest {
    private val serveur = MockWebServer()

    @After fun arreter() = serveur.shutdown()

    @Test fun uneConnexionFermeeParLeServeurNeFaitPasEchouerLaRequeteSuivante() {
        repeat(2) {
            serveur.enqueue(MockResponse().setBody("""{"data":[]}""")
                .setSocketPolicy(SocketPolicy.DISCONNECT_AT_END))
        }
        val requete = Request.Builder().url(serveur.url("/api/villes")).build()
        repeat(2) {
            DisparitionsApi.client.newCall(requete).execute().use { assertEquals(200, it.code) }
        }
        assertEquals(2, serveur.requestCount)
    }
}
