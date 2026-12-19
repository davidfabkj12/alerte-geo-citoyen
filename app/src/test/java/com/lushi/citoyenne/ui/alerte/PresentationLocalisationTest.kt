package com.lushi.citoyenne.ui.alerte

import com.lushi.citoyenne.R
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PresentationLocalisationTest {

    private val position = GpsState.Ready(-11.66, 27.48)

    @Test
    fun `le SOS n'est actif qu'avec une position et l'accord de l'etat d'alerte`() {
        assertTrue(sosActivable(position, autoriseParAlerte = true))
        assertFalse(sosActivable(position, autoriseParAlerte = false))
        // Régression observée : l'état d'alerte réactivait le SOS pendant la recherche.
        listOf(
            GpsState.Searching,
            GpsState.Unavailable,
            GpsState.LocalisationCoupee,
            GpsState.PermissionRefusee(approximative = true, definitive = false),
            null
        ).forEach { assertFalse("$it", sosActivable(it, autoriseParAlerte = true)) }
    }

    @Test
    fun `permission refusee une premiere fois propose de l'autoriser`() {
        val p = presentationLocalisation(GpsState.PermissionRefusee(approximative = false, definitive = false))
        assertEquals(R.string.loc_permission_refusee, p.message)
        assertEquals(ActionLocalisation.AUTORISER, p.action)
    }

    @Test
    fun `position approximative seule demande la position precise`() {
        val p = presentationLocalisation(GpsState.PermissionRefusee(approximative = true, definitive = false))
        assertEquals(R.string.loc_position_approximative, p.message)
        assertEquals(ActionLocalisation.AUTORISER_PRECISE, p.action)
    }

    @Test
    fun `refus definitif renvoie vers les parametres de l'application`() {
        listOf(true, false).forEach { approximative ->
            val p = presentationLocalisation(GpsState.PermissionRefusee(approximative, definitive = true))
            assertEquals(ActionLocalisation.OUVRIR_PARAMETRES_APPLI, p.action)
        }
    }

    @Test
    fun `localisation coupee propose de l'activer`() {
        val p = presentationLocalisation(GpsState.LocalisationCoupee)
        assertEquals(R.string.loc_desactivee, p.message)
        assertEquals(ActionLocalisation.OUVRIR_PARAMETRES_LOCALISATION, p.action)
    }

    @Test
    fun `recherche et position obtenue ne proposent aucune action`() {
        assertNull(presentationLocalisation(GpsState.Searching).action)
        assertNull(presentationLocalisation(position).action)
    }
}
