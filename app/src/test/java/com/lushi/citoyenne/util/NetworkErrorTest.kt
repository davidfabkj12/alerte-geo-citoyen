package com.lushi.citoyenne.util

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.io.IOException
import java.net.ConnectException
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import javax.xml.parsers.DocumentBuilderFactory

class NetworkErrorTest {

    @Test
    fun `timeout signale une reponse lente`() {
        assertTrue(messageReseau(SocketTimeoutException()).contains("tarde"))
    }

    @Test
    fun `hote inconnu signale une connexion impossible`() {
        assertTrue(messageReseau(UnknownHostException()).contains("Connexion impossible"))
    }

    @Test
    fun `connexion refusee signale une connexion impossible`() {
        assertTrue(messageReseau(ConnectException()).contains("Connexion impossible"))
    }

    @Test
    fun `autre erreur reseau reste un probleme de connexion`() {
        assertTrue(messageReseau(IOException()).contains("connexion réseau"))
    }

    @Test
    fun `exception non-reseau signalee comme inattendue (pas comme reseau)`() {
        val msg = messageReseau(IllegalStateException("bug"))
        assertTrue(msg.contains("inattendue"))
    }

    /** « Serveur » ne dit rien à une personne qui attend du secours. */
    @Test
    fun `aucun texte affiche ne parle de serveur`() {
        val textes = File("src/main/res/values").listFiles()!!.filter { it.extension == "xml" }.flatMap { fichier ->
            val noeuds = DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(fichier)
                .getElementsByTagName("string")
            (0 until noeuds.length).map { noeuds.item(it).textContent }
        } + listOf(SocketTimeoutException(), ConnectException(), IOException(), IllegalStateException()).map(::messageReseau)
        assertTrue("textes introuvables", textes.size > 100)
        assertEquals(emptyList<String>(), textes.filter { it.contains("serveur", ignoreCase = true) })
    }
}
