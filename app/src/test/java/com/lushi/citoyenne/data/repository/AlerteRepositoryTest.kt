package com.lushi.citoyenne.data.repository

import com.lushi.citoyenne.data.local.TokenManager
import com.lushi.citoyenne.data.model.AlerteData
import com.lushi.citoyenne.data.model.AlerteHistorique
import com.lushi.citoyenne.data.model.AnnulerAlerteResponse
import com.lushi.citoyenne.data.model.CreateAlerteData
import com.lushi.citoyenne.data.model.CreateAlerteResponse
import com.lushi.citoyenne.data.model.ConfigUrgence
import com.lushi.citoyenne.data.model.ConfigUrgenceResponse
import com.lushi.citoyenne.data.model.NumeroUrgence
import com.lushi.citoyenne.data.model.MesAlertesResponse
import com.lushi.citoyenne.data.model.SecouristeNotif
import com.lushi.citoyenne.data.network.ApiService
import io.mockk.coEvery
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import okhttp3.MediaType.Companion.toMediaTypeOrNull
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import retrofit2.Response
import java.net.UnknownHostException

@OptIn(ExperimentalCoroutinesApi::class)
class AlerteRepositoryTest {

    private lateinit var api: ApiService
    private lateinit var tokenManager: TokenManager
    private lateinit var repo: AlerteRepository

    @Before
    fun setup() {
        api = mockk()
        tokenManager = mockk(relaxed = true)
        every { tokenManager.getToken() } returns "tok"
        repo = AlerteRepository(api, tokenManager)
    }

    private fun corpsErreur(json: String) =
        json.toResponseBody("application/json".toMediaTypeOrNull())

    @Test
    fun `creerAlerte succes lit l'alerte imbriquee sous data alerte`() = runTest {
        // Régression : le backend renvoie data.alerte (+ data.secouriste), pas data.id.
        val alerte = AlerteData("a1", "en_attente", "medical", -11.6, 27.4, null)
        coEvery { api.createAlerte(any(), any()) } returns
            Response.success(CreateAlerteResponse(true, null, CreateAlerteData(alerte, null)))

        val r = repo.creerAlerte(-11.6, 27.4, "medical")

        assertTrue(r is AuthResult.Success)
        assertEquals("a1", (r as AuthResult.Success).data.id)
    }

    @Test
    fun `creerAlerte 409 remonte le message serveur depuis errorBody`() = runTest {
        coEvery { api.createAlerte(any(), any()) } returns Response.error(
            409,
            corpsErreur("""{"success":false,"message":"Vous avez déjà une alerte en cours."}""")
        )

        val r = repo.creerAlerte(-11.6, 27.4, "medical")

        assertTrue(r is AuthResult.Error)
        assertEquals("Vous avez déjà une alerte en cours.", (r as AuthResult.Error).message)
    }

    @Test
    fun `creerAlerte interrompue n'est pas prise pour un refus`() = runTest {
        // Tâche arrêtée par Android ou écran fermé pendant l'envoi : ce n'est pas une réponse du serveur.
        coEvery { api.createAlerte(any(), any()) } coAnswers { awaitCancellation() }
        var resultat: AuthResult<AlerteData>? = null
        val envoi = launch { resultat = repo.creerAlerte(-11.6, 27.4, "medical") }
        runCurrent()

        envoi.cancelAndJoin()

        assertNull(resultat)
    }

    @Test
    fun `creerAlerte sans token renvoie session expiree`() = runTest {
        every { tokenManager.getToken() } returns null
        val r = repo.creerAlerte(-11.6, 27.4, "medical")
        assertTrue(r is AuthResult.Error)
        assertTrue((r as AuthResult.Error).message.contains("Session expirée"))
    }

    @Test
    fun `annulerAlerte succes`() = runTest {
        coEvery { api.annulerAlerte(any(), any()) } returns
            Response.success(AnnulerAlerteResponse(true, "Alerte annulée"))
        val r = repo.annulerAlerte("a1")
        assertTrue(r is AuthResult.Success)
    }

    @Test
    fun `annulerAlerte 409 remonte le message serveur`() = runTest {
        coEvery { api.annulerAlerte(any(), any()) } returns Response.error(
            409,
            corpsErreur("""{"success":false,"message":"Cette alerte a été prise en charge"}""")
        )
        val r = repo.annulerAlerte("a1")
        assertTrue(r is AuthResult.Error)
        assertTrue((r as AuthResult.Error).message.contains("prise en charge"))
    }

    @Test
    fun `mesAlertes succes renvoie la liste avec secouriste imbrique`() = runTest {
        val sec = SecouristeNotif("u1", "Secouriste", "Demo", "+243970000003", "Hôpital Général", -11.66, 27.47)
        val hist = AlerteHistorique("a1", "medical", "en_cours", -11.6, 27.4, null, null, sec)
        coEvery { api.mesAlertes(any()) } returns
            Response.success(MesAlertesResponse(true, null, listOf(hist)))

        val r = repo.mesAlertes()

        assertTrue(r is AuthResult.Success)
        val data = (r as AuthResult.Success).data
        assertEquals(1, data.size)
        assertEquals("u1", data[0].secouriste?.id)
    }

    @Test
    fun `exception reseau est traduite en message reseau`() = runTest {
        coEvery { api.createAlerte(any(), any()) } throws UnknownHostException()
        val r = repo.creerAlerte(-11.6, 27.4, "medical")
        assertTrue(r is AuthResult.Error)
        assertTrue((r as AuthResult.Error).message.contains("Connexion impossible"))
    }

    // --- Numéros d'urgence (escalade) ---

    @Test
    fun `numerosUrgence renvoie la liste configuree cote serveur`() = runTest {
        val numeros = listOf(NumeroUrgence("Protection civile", "+243000000000"))
        coEvery { api.configUrgence(any()) } returns
            Response.success(ConfigUrgenceResponse(true, null, ConfigUrgence(numeros)))

        assertEquals(numeros, repo.numerosUrgence())
    }

    @Test
    fun `numerosUrgence hors reseau - liste vide sans exception`() = runTest {
        coEvery { api.configUrgence(any()) } throws UnknownHostException()

        assertTrue(repo.numerosUrgence().isEmpty())
    }

    // --- SOS hors ligne ---

    @Test
    fun `panne reseau - erreur marquee reseau (le SOS sera renvoye)`() = runTest {
        coEvery { api.createAlerte(any(), any()) } throws UnknownHostException()

        val r = repo.creerAlerte(-11.6, 27.4, "medical", cleClient = "cle-1")

        assertTrue((r as AuthResult.Error).reseau)
    }

    @Test
    fun `panne du serveur - le SOS sera renvoye comme sans reseau`() = runTest {
        for (code in listOf(500, 502, 503, 504)) {
            // 502 à 504 viennent du proxy, avec une page HTML.
            coEvery { api.createAlerte(any(), any()) } returns
                Response.error(code, corpsErreur("<html>panne</html>"))

            val r = repo.creerAlerte(-11.6, 27.4, "medical", cleClient = "cle-1")

            assertTrue("$code", (r as AuthResult.Error).reseau)
        }
    }

    @Test
    fun `refus du serveur - erreur non reseau`() = runTest {
        coEvery { api.createAlerte(any(), any()) } returns Response.error(
            409, corpsErreur("""{"success":false,"message":"Vous avez déjà une alerte en cours."}""")
        )

        val r = repo.creerAlerte(-11.6, 27.4, "medical", cleClient = "cle-1")

        assertTrue(!(r as AuthResult.Error).reseau)
    }

    @Test
    fun `la cle et l'heure du SOS partent dans la requete`() = runTest {
        val requete = io.mockk.slot<com.lushi.citoyenne.data.model.CreateAlerteRequest>()
        coEvery { api.createAlerte(any(), capture(requete)) } throws UnknownHostException()

        repo.creerAlerte(-11.6, 27.4, "medical", cleClient = "cle-9", declencheeAt = "2026-10-25T10:00:00.000Z")

        assertEquals("cle-9", requete.captured.cle_client)
        assertEquals("2026-10-25T10:00:00.000Z", requete.captured.declenchee_at)
    }

    @Test
    fun `la precision et l'heure de la position partent dans la requete`() = runTest {
        val requete = io.mockk.slot<com.lushi.citoyenne.data.model.CreateAlerteRequest>()
        coEvery { api.createAlerte(any(), capture(requete)) } throws UnknownHostException()

        repo.creerAlerte(-11.6, 27.4, "medical", precisionM = 1200f, positionAt = "2026-12-19T17:52:00.000Z")

        assertEquals(1200f, requete.captured.precision_m)
        assertEquals("2026-12-19T17:52:00.000Z", requete.captured.position_at)
    }
}
