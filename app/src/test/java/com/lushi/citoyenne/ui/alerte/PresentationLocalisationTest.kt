package com.lushi.citoyenne.ui.alerte

import com.lushi.citoyenne.R
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PresentationLocalisationTest {

    private val position = GpsState.Ready(-11.66, 27.48)
    private val approximative = GpsState.Ready(-11.66, 27.48, precisionM = 2000f, approximative = true)

    @Test
    fun `le SOS n'est actif qu'avec une position et l'accord de l'etat d'alerte`() {
        assertTrue(sosActivable(position, autoriseParAlerte = true))
        assertFalse(sosActivable(position, autoriseParAlerte = false))
        // Régression observée : l'état d'alerte réactivait le SOS pendant la recherche.
        listOf(
            GpsState.Searching,
            GpsState.Unavailable,
            GpsState.LocalisationCoupee,
            GpsState.PermissionRefusee(definitive = false),
            null
        ).forEach { assertFalse("$it", sosActivable(it, autoriseParAlerte = true)) }
    }

    @Test
    fun `une position approximative permet le SOS et propose la position precise`() {
        assertTrue(sosActivable(approximative, autoriseParAlerte = true))
        val p = presentationLocalisation(approximative)
        assertEquals(R.string.loc_position_approximative, p.message)
        assertEquals(ActionLocalisation.AUTORISER_PRECISE, p.action)
        assertFalse(p.numerosUrgence)
    }

    @Test
    fun `permission refusee une premiere fois propose de l'autoriser`() {
        val p = presentationLocalisation(GpsState.PermissionRefusee(definitive = false))
        assertEquals(R.string.loc_permission_refusee, p.message)
        assertEquals(ActionLocalisation.AUTORISER, p.action)
    }

    @Test
    fun `refus definitif renvoie vers les parametres de l'application`() {
        val p = presentationLocalisation(GpsState.PermissionRefusee(definitive = true))
        assertEquals(ActionLocalisation.OUVRIR_PARAMETRES_APPLI, p.action)
    }

    @Test
    fun `localisation coupee propose de l'activer`() {
        val p = presentationLocalisation(GpsState.LocalisationCoupee)
        assertEquals(R.string.loc_desactivee, p.message)
        assertEquals(ActionLocalisation.OUVRIR_PARAMETRES_LOCALISATION, p.action)
    }

    @Test
    fun `sans position possible, les numeros d'urgence sont proposes`() {
        listOf(
            GpsState.PermissionRefusee(definitive = false),
            GpsState.PermissionRefusee(definitive = true),
            GpsState.LocalisationCoupee,
            GpsState.Unavailable
        ).forEach { assertTrue("$it", presentationLocalisation(it).numerosUrgence) }
        listOf(GpsState.Searching, position, approximative)
            .forEach { assertFalse("$it", presentationLocalisation(it).numerosUrgence) }
    }

    @Test
    fun `recherche et position obtenue ne proposent aucune action`() {
        assertNull(presentationLocalisation(GpsState.Searching).action)
        assertNull(presentationLocalisation(position).action)
    }

    @Test
    fun `l'encadre n'apparait que si l'utilisateur peut agir`() {
        listOf(GpsState.Searching, position).forEach {
            assertFalse("$it", presentationLocalisation(it).encadre)
        }
        listOf(
            approximative,
            GpsState.PermissionRefusee(definitive = false),
            GpsState.LocalisationCoupee,
            GpsState.Unavailable
        ).forEach {
            assertTrue("$it", presentationLocalisation(it).encadre)
            assertTrue("$it sans message", presentationLocalisation(it).message != null)
        }
        assertNull("une position obtenue n'appelle aucun message", presentationLocalisation(position).message)
    }

    @Test
    fun `la position vieillit apres deux minutes sans desactiver le SOS`() {
        val maintenant = 100_000_000L
        assertEquals(AgePosition(null, null, 1L), agePosition(maintenant - 120_000, maintenant))
        assertEquals(AgePosition(R.string.loc_position_ancienne, 2L, 59_999L),
            agePosition(maintenant - 120_001, maintenant))
        assertEquals(1440L, agePosition(maintenant - 86_400_000, maintenant).minutes)
        for (date in listOf(null, 0L, maintenant + 1)) {
            assertEquals(R.string.loc_age_inconnu, agePosition(date, maintenant).message)
            assertTrue(sosActivable(position.copy(mesureeA = date), true))
        }
    }
}
