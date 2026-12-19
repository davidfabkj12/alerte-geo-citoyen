package com.lushi.citoyenne.util

import android.app.NotificationManager
import org.junit.Assert.assertEquals
import org.junit.Test

class BlocageNotificationsTest {

    @Test
    fun `notifications autorisees et canal pas encore cree`() {
        assertEquals(BlocageNotifications.AUCUN, blocageNotifications(true, null))
    }

    @Test
    fun `notifications autorisees et canal actif`() {
        assertEquals(BlocageNotifications.AUCUN, blocageNotifications(true, NotificationManager.IMPORTANCE_HIGH))
    }

    @Test
    fun `permission refusee ou notifications coupees pour l application`() {
        assertEquals(BlocageNotifications.APPLICATION, blocageNotifications(false, null))
        assertEquals(BlocageNotifications.APPLICATION, blocageNotifications(false, NotificationManager.IMPORTANCE_HIGH))
    }

    @Test
    fun `canal des alertes coupe dans les reglages`() {
        assertEquals(BlocageNotifications.CANAL, blocageNotifications(true, NotificationManager.IMPORTANCE_NONE))
    }

    @Test
    fun `canal en importance basse reste affiche`() {
        assertEquals(BlocageNotifications.AUCUN, blocageNotifications(true, NotificationManager.IMPORTANCE_LOW))
    }
}
