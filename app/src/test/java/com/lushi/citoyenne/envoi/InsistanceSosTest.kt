package com.lushi.citoyenne.envoi

import com.lushi.citoyenne.data.local.SosEnAttente
import com.lushi.citoyenne.data.model.AlerteData
import com.lushi.citoyenne.data.repository.AuthResult
import com.lushi.citoyenne.util.DateUtils
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.currentTime
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class InsistanceSosTest {

    private val recu = AuthResult.Success(AlerteData("a1", "en_attente", "securite", -11.6, 27.4, null))
    private val sansReseau = AuthResult.Error("Pas de connexion", reseau = true)
    private var sos: SosEnAttente? = SosEnAttente(
        "cle", "securite", -11.6, 27.4, null, DateUtils.isoDepuis(0)
    )
    private val cles = mutableListOf<String>()

    private suspend fun TestScope.executer(
        depart: Long = 0,
        reponse: suspend (Int) -> AuthResult<AlerteData>
    ) = InsistanceSos({ sos }, { cles += it.cle; reponse(cles.size) }, { depart + currentTime }).executer()

    @Test
    fun `sans reponse, reessaie toutes les trois secondes avec la meme cle`() = runTest {
        val r = executer { if (it < 20) sansReseau else recu }

        assertEquals(recu, r)
        assertEquals(19 * InsistanceSos.PAUSE_MS, currentTime)
        assertEquals(setOf("cle"), cles.toSet())
    }

    @Test
    fun `une reponse du serveur arrete l'insistance`() = runTest {
        // Panne, limite d'envois, refus : insister épuiserait la limite d'envois du compte.
        for (code in listOf(500, 429, 409)) {
            cles.clear()
            val erreur = AuthResult.Error("x", reseau = code >= 500, codeHttp = code)
            assertEquals(erreur, executer { erreur })
            assertEquals(1, cles.size)
        }
    }

    @Test
    fun `un SOS annule n'est plus envoye`() = runTest {
        val r = executer { sos = null; sansReseau }

        assertNull(r)
        assertEquals(1, cles.size)
    }

    @Test
    fun `rend la main avant la limite de dix minutes d'Android`() = runTest {
        // Pire cas : connexion, envoi et réponse épuisent chacun leur délai de 30 s.
        executer { delay(90_000); sansReseau }

        assertTrue(currentTime < 10 * 60_000L)
    }

    @Test
    fun `apres trente minutes, un seul essai par execution`() = runTest {
        executer(depart = InsistanceSos.DUREE_INSISTANCE_MS) { sansReseau }

        assertEquals(1, cles.size)
    }
}
