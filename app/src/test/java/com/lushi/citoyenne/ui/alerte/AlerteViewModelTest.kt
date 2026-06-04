package com.lushi.citoyenne.ui.alerte

import androidx.arch.core.executor.testing.InstantTaskExecutorRule
import com.lushi.citoyenne.data.model.AlerteData
import com.lushi.citoyenne.data.model.AlerteHistorique
import com.lushi.citoyenne.data.repository.AlerteRepository
import com.lushi.citoyenne.data.repository.AuthResult
import com.lushi.citoyenne.util.MainDispatcherRule
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.mockk
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test

class AlerteViewModelTest {

    @get:Rule
    val instantTask = InstantTaskExecutorRule()

    @get:Rule
    val mainDispatcher = MainDispatcherRule()

    private lateinit var repo: AlerteRepository
    private lateinit var vm: AlerteViewModel

    @Before
    fun setup() {
        repo = mockk()
        vm = AlerteViewModel(repo)
    }

    private fun alerteData(id: String = "a1", statut: String = "en_attente") =
        AlerteData(id, statut, "medical", -11.6, 27.4, null)

    // --- État GPS / type ---

    @Test
    fun `setGpsPosition passe l'etat en Ready`() {
        vm.setGpsPosition(-11.6, 27.4)
        assertTrue(vm.gpsState.value is GpsState.Ready)
    }

    @Test
    fun `setTypeIncident met a jour le type`() {
        vm.setTypeIncident("incendie")
        assertEquals("incendie", vm.typeIncident.value)
    }

    // --- Envoi d'alerte ---

    @Test
    fun `envoyerAlerte sans position GPS renvoie une erreur sans appeler le repo`() {
        // gpsState par défaut = Searching
        vm.envoyerAlerte(null)
        assertTrue(vm.uiState.value is AlerteUiState.Error)
        coVerify(exactly = 0) { repo.creerAlerte(any(), any(), any(), any()) }
    }

    @Test
    fun `envoyerAlerte avec GPS pret et succes passe en Success`() {
        coEvery { repo.creerAlerte(any(), any(), any(), any()) } returns
            AuthResult.Success(alerteData())
        vm.setGpsPosition(-11.6, 27.4)

        vm.envoyerAlerte(null)

        assertTrue(vm.uiState.value is AlerteUiState.Success)
    }

    @Test
    fun `envoyerAlerte en erreur repo passe en Error`() {
        coEvery { repo.creerAlerte(any(), any(), any(), any()) } returns
            AuthResult.Error("Vous avez déjà une alerte en cours.")
        vm.setGpsPosition(-11.6, 27.4)

        vm.envoyerAlerte(null)

        val s = vm.uiState.value
        assertTrue(s is AlerteUiState.Error)
        assertEquals("Vous avez déjà une alerte en cours.", (s as AlerteUiState.Error).message)
    }

    // --- Annulation ---

    @Test
    fun `annuler sans alerte en cours revient a Idle sans appeler le repo`() {
        vm.annuler()
        assertEquals(AlerteUiState.Idle, vm.uiState.value)
        coVerify(exactly = 0) { repo.annulerAlerte(any()) }
    }

    @Test
    fun `annuler une alerte envoyee appelle le repo et passe en Annulee`() {
        coEvery { repo.creerAlerte(any(), any(), any(), any()) } returns
            AuthResult.Success(alerteData(id = "a1"))
        coEvery { repo.annulerAlerte("a1") } returns AuthResult.Success(Unit)
        vm.setGpsPosition(-11.6, 27.4)
        vm.envoyerAlerte(null) // fixe l'id interne

        vm.annuler()

        assertTrue(vm.uiState.value is AlerteUiState.Annulee)
        coVerify { repo.annulerAlerte("a1") }
    }

    // --- Restauration de l'alerte active ---

    @Test
    fun `restaurerAlerteActive expose une alerte active`() {
        val active = AlerteHistorique("a1", "medical", "en_cours", -11.6, 27.4, null, null, null)
        coEvery { repo.mesAlertes() } returns AuthResult.Success(listOf(active))

        vm.restaurerAlerteActive()

        val s = vm.uiState.value
        assertTrue(s is AlerteUiState.Active)
        assertEquals("a1", (s as AlerteUiState.Active).alerte.id)
    }

    @Test
    fun `restaurerAlerteActive ignore les alertes terminees (reste Idle)`() {
        val close = AlerteHistorique("a1", "medical", "cloture", -11.6, 27.4, null, null, null)
        coEvery { repo.mesAlertes() } returns AuthResult.Success(listOf(close))

        vm.restaurerAlerteActive()

        assertEquals(AlerteUiState.Idle, vm.uiState.value)
    }

    @Test
    fun `restaurer puis annuler utilise l'id restaure`() {
        val active = AlerteHistorique("a9", "medical", "en_attente", -11.6, 27.4, null, null, null)
        coEvery { repo.mesAlertes() } returns AuthResult.Success(listOf(active))
        coEvery { repo.annulerAlerte("a9") } returns AuthResult.Success(Unit)

        vm.restaurerAlerteActive()
        vm.annuler()

        coVerify { repo.annulerAlerte("a9") }
        assertTrue(vm.uiState.value is AlerteUiState.Annulee)
    }
}
