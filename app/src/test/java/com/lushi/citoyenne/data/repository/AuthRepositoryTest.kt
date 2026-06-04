package com.lushi.citoyenne.data.repository

import com.lushi.citoyenne.data.local.TokenManager
import com.lushi.citoyenne.data.model.AuthData
import com.lushi.citoyenne.data.model.AuthResponse
import com.lushi.citoyenne.data.model.UserData
import com.lushi.citoyenne.data.network.ApiService
import io.mockk.coEvery
import io.mockk.mockk
import io.mockk.verify
import kotlinx.coroutines.test.runTest
import okhttp3.MediaType.Companion.toMediaTypeOrNull
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import retrofit2.Response
import java.net.ConnectException

class AuthRepositoryTest {

    private lateinit var api: ApiService
    private lateinit var tokenManager: TokenManager
    private lateinit var repo: AuthRepository

    @Before
    fun setup() {
        api = mockk()
        tokenManager = mockk(relaxed = true)
        repo = AuthRepository(api, tokenManager)
    }

    private fun corpsErreur(json: String) =
        json.toResponseBody("application/json".toMediaTypeOrNull())

    private val user = UserData("u1", "Citoyen", "David", "d@alerte.cd", "+243970000002", "citoyen")

    @Test
    fun `login succes sauvegarde le token et l'identite`() = runTest {
        coEvery { api.login(any()) } returns
            Response.success(AuthResponse(true, null, AuthData("jeton", user)))

        val r = repo.login("d@alerte.cd", "password123")

        assertTrue(r is AuthResult.Success)
        verify { tokenManager.saveToken("jeton") }
        verify { tokenManager.saveUserId("u1") }
    }

    @Test
    fun `login 403 compte suspendu remonte le message serveur`() = runTest {
        coEvery { api.login(any()) } returns Response.error(
            403,
            corpsErreur("""{"success":false,"message":"Compte suspendu. Contactez un administrateur."}""")
        )

        val r = repo.login("d@alerte.cd", "password123")

        assertTrue(r is AuthResult.Error)
        assertTrue((r as AuthResult.Error).message.contains("suspendu"))
        verify(exactly = 0) { tokenManager.saveToken(any()) }
    }

    @Test
    fun `register 409 email deja utilise remonte le message serveur`() = runTest {
        coEvery { api.register(any()) } returns Response.error(
            409,
            corpsErreur("""{"success":false,"message":"Email ou téléphone déjà utilisé"}""")
        )

        val r = repo.register("N", "P", "+243900000000", "x@x.cd", "password123")

        assertTrue(r is AuthResult.Error)
        assertTrue((r as AuthResult.Error).message.contains("déjà utilisé"))
    }

    @Test
    fun `login exception reseau est traduite`() = runTest {
        coEvery { api.login(any()) } throws ConnectException()
        val r = repo.login("d@alerte.cd", "password123")
        assertTrue(r is AuthResult.Error)
        assertTrue((r as AuthResult.Error).message.contains("injoignable"))
    }
}
