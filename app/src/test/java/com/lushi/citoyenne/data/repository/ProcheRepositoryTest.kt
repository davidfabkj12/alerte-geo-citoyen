package com.lushi.citoyenne.data.repository

import com.lushi.citoyenne.data.local.TokenManager
import com.lushi.citoyenne.data.model.Proche
import com.lushi.citoyenne.data.model.ProcheActionResponse
import com.lushi.citoyenne.data.model.ProchesResponse
import com.lushi.citoyenne.data.network.ApiService
import io.mockk.coEvery
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.test.runTest
import okhttp3.MediaType.Companion.toMediaTypeOrNull
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import retrofit2.Response
import java.net.SocketTimeoutException

class ProcheRepositoryTest {

    private lateinit var api: ApiService
    private lateinit var tokenManager: TokenManager
    private lateinit var repo: ProcheRepository

    @Before
    fun setup() {
        api = mockk()
        tokenManager = mockk(relaxed = true)
        every { tokenManager.getToken() } returns "tok"
        repo = ProcheRepository(api, tokenManager)
    }

    private fun corpsErreur(json: String) =
        json.toResponseBody("application/json".toMediaTypeOrNull())

    private val unProche = Proche(
        id = "p1",
        proche_utilisateur_id = "u9",
        statut_invitation = "accepte",
        nom = "Kabamba",
        prenom = "Joel",
        email = "joel@x.cd",
        telephone = "+243900000000",
        created_at = null
    )

    @Test
    fun `mesProches succes renvoie la liste`() = runTest {
        coEvery { api.mesProches(any()) } returns
            Response.success(ProchesResponse(true, null, listOf(unProche)))
        val r = repo.mesProches()
        assertTrue(r is AuthResult.Success)
        assertEquals(1, (r as AuthResult.Success).data.size)
    }

    @Test
    fun `mesProches erreur remonte le message serveur`() = runTest {
        coEvery { api.mesProches(any()) } returns Response.error(
            500,
            corpsErreur("""{"success":false,"message":"Service indisponible"}""")
        )
        val r = repo.mesProches()
        assertTrue(r is AuthResult.Error)
        assertEquals("Service indisponible", (r as AuthResult.Error).message)
    }

    @Test
    fun `inviter succes renvoie le message du serveur`() = runTest {
        coEvery { api.inviterProche(any(), any()) } returns
            Response.success(ProcheActionResponse(true, "Invitation envoyée"))
        val r = repo.inviter("ami@x.cd")
        assertTrue(r is AuthResult.Success)
        assertEquals("Invitation envoyée", (r as AuthResult.Success).data)
    }

    @Test
    fun `appel sans token renvoie session expiree`() = runTest {
        every { tokenManager.getToken() } returns null
        val r = repo.mesProches()
        assertTrue(r is AuthResult.Error)
        assertTrue((r as AuthResult.Error).message.contains("Session expirée"))
    }

    @Test
    fun `timeout est traduit en message reseau`() = runTest {
        coEvery { api.mesProches(any()) } throws SocketTimeoutException()
        val r = repo.mesProches()
        assertTrue(r is AuthResult.Error)
        assertTrue((r as AuthResult.Error).message.contains("trop de temps"))
    }
}
