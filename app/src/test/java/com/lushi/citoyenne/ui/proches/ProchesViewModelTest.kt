package com.lushi.citoyenne.ui.proches

import androidx.arch.core.executor.testing.InstantTaskExecutorRule
import com.lushi.citoyenne.data.model.Proche
import com.lushi.citoyenne.data.repository.AuthResult
import com.lushi.citoyenne.data.repository.ProcheRepository
import com.lushi.citoyenne.util.MainDispatcherRule
import io.mockk.coEvery
import io.mockk.mockk
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Rule
import org.junit.Test

class ProchesViewModelTest {

    @get:Rule
    val instantTask = InstantTaskExecutorRule()

    @get:Rule
    val mainDispatcher = MainDispatcherRule()

    private lateinit var repo: ProcheRepository
    private lateinit var vm: ProchesViewModel

    @Before
    fun setup() {
        repo = mockk()
        vm = ProchesViewModel(repo)
    }

    private fun proche(id: String = "p1") = Proche(
        id = id,
        proche_utilisateur_id = "u9",
        statut_invitation = "accepte",
        nom = "Kabamba",
        prenom = "Joel",
        email = "joel@x.cd",
        telephone = null,
        created_at = null
    )

    @Test
    fun `charger succes remplit la liste et efface l'erreur`() {
        coEvery { repo.mesProches() } returns AuthResult.Success(listOf(proche()))
        coEvery { repo.invitationsRecues() } returns AuthResult.Success(emptyList())

        vm.charger()

        assertEquals(1, vm.proches.value?.size)
        assertNull(vm.erreurChargement.value)
    }

    @Test
    fun `charger en erreur renseigne erreurChargement (pas un message ponctuel)`() {
        coEvery { repo.mesProches() } returns AuthResult.Error("Service indisponible")
        coEvery { repo.invitationsRecues() } returns AuthResult.Error("idem")

        vm.charger()

        assertEquals("Service indisponible", vm.erreurChargement.value)
    }

    @Test
    fun `inviter succes publie le message serveur`() {
        coEvery { repo.inviter("ami@x.cd") } returns AuthResult.Success("Invitation envoyée")
        // l'action recharge ensuite la liste
        coEvery { repo.mesProches() } returns AuthResult.Success(emptyList())
        coEvery { repo.invitationsRecues() } returns AuthResult.Success(emptyList())

        vm.inviter("ami@x.cd")

        assertEquals("Invitation envoyée", vm.message.value)
    }
}
