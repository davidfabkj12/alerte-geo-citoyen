package com.lushi.citoyenne.util

import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.IOException
import java.net.ConnectException
import java.net.SocketTimeoutException
import java.net.UnknownHostException

class NetworkErrorTest {

    @Test
    fun `timeout signale un serveur lent`() {
        assertTrue(messageReseau(SocketTimeoutException()).contains("trop de temps"))
    }

    @Test
    fun `hote inconnu signale serveur injoignable`() {
        assertTrue(messageReseau(UnknownHostException()).contains("injoignable"))
    }

    @Test
    fun `connexion refusee signale serveur injoignable`() {
        assertTrue(messageReseau(ConnectException()).contains("injoignable"))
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
}
