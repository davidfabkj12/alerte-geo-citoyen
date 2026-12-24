package com.lushi.citoyenne.ui.alerte

import androidx.arch.core.executor.testing.InstantTaskExecutorRule
import androidx.lifecycle.viewModelScope
import com.lushi.citoyenne.data.local.SosEnAttente
import com.lushi.citoyenne.data.local.SosEnAttenteStore
import com.lushi.citoyenne.data.local.TokenManager
import com.lushi.citoyenne.data.model.AlerteData
import com.lushi.citoyenne.data.model.AlerteHistorique
import com.lushi.citoyenne.data.network.ApiService
import com.lushi.citoyenne.data.repository.AlerteRepository
import com.lushi.citoyenne.data.repository.AuthResult
import com.lushi.citoyenne.envoi.PlanificateurSos
import com.lushi.citoyenne.util.MainDispatcherRule
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import io.mockk.slot
import io.mockk.verify
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.cancel
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import retrofit2.Response

class AlerteViewModelTest {

    @get:Rule
    val instantTask = InstantTaskExecutorRule()

    @get:Rule
    val mainDispatcher = MainDispatcherRule()

    private lateinit var repo: AlerteRepository
    private lateinit var store: SosEnMemoire
    private lateinit var planificateur: PlanificateurSos
    private lateinit var vm: AlerteViewModel

    /** Stockage en mémoire du SOS en attente (remplace les préférences chiffrées). */
    class SosEnMemoire : SosEnAttenteStore {
        var sos: SosEnAttente? = null
        override fun sauver(sos: SosEnAttente) { this.sos = sos }
        override fun lire() = sos
        override fun effacer() { sos = null }
        var refus: String? = null
        override fun noterRefus(message: String) { refus = message }
        override fun lireRefus() = refus
        override fun effacerRefus() { refus = null }
    }

    @Before
    fun setup() {
        repo = mockk()
        store = SosEnMemoire()
        planificateur = mockk(relaxed = true)
        vm = AlerteViewModel(repo, store, planificateur)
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
    fun `une nouvelle recherche n'efface pas une position obtenue`() {
        vm.setGpsPosition(-11.6, 27.4)
        vm.setGpsEtat(GpsState.Searching)
        assertTrue(vm.gpsState.value is GpsState.Ready)
        vm.setGpsEtat(GpsState.PermissionRefusee(definitive = true))
        assertTrue(vm.gpsState.value is GpsState.PermissionRefusee)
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
        coVerify(exactly = 0) { repo.creerAlerte(any(), any(), any(), any(), any(), any(), any(), any()) }
    }

    @Test
    fun `envoyerAlerte avec GPS pret et succes passe en Success`() {
        coEvery { repo.creerAlerte(any(), any(), any(), any(), any(), any(), any(), any()) } returns
            AuthResult.Success(alerteData())
        vm.setGpsPosition(-11.6, 27.4)

        vm.envoyerAlerte(null)

        assertTrue(vm.uiState.value is AlerteUiState.Success)
    }

    @Test
    fun `envoyerAlerte en erreur repo passe en Error`() {
        coEvery { repo.creerAlerte(any(), any(), any(), any(), any(), any(), any(), any()) } returns
            AuthResult.Error("Vous avez déjà une alerte en cours.")
        vm.setGpsPosition(-11.6, 27.4)

        vm.envoyerAlerte(null)

        val s = vm.uiState.value
        assertTrue(s is AlerteUiState.Error)
        assertEquals("Vous avez déjà une alerte en cours.", (s as AlerteUiState.Error).message)
    }

    @Test
    fun `envoyerAlerte transmet la precision et l'heure de la position, et les memorise`() {
        val precision = mutableListOf<Float?>()
        val heure = mutableListOf<String?>()
        coEvery {
            repo.creerAlerte(any(), any(), any(), any(), any(), any(), captureNullable(precision), captureNullable(heure))
        } returns AuthResult.Error("pas de réseau", reseau = true)
        // 19/12/2026 17:52:00 UTC
        vm.setGpsPosition(-11.6, 27.4, precisionM = 1200f, mesureeA = 1_797_702_720_000L, approximative = true)

        vm.envoyerAlerte(null)

        assertEquals(listOf<Float?>(1200f), precision)
        assertEquals(listOf<String?>("2026-12-19T17:52:00.000Z"), heure)
        assertEquals(1200f, store.sos?.precisionM)
        assertEquals("2026-12-19T17:52:00.000Z", store.sos?.positionAt)
    }

    @Test
    fun `une position approximative permet d'envoyer le SOS`() {
        coEvery { repo.creerAlerte(any(), any(), any(), any(), any(), any(), any(), any()) } returns
            AuthResult.Success(alerteData())
        vm.setGpsPosition(-11.6, 27.4, precisionM = 2000f, approximative = true)

        vm.envoyerAlerte(null)

        assertTrue(vm.uiState.value is AlerteUiState.Success)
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
        coEvery { repo.creerAlerte(any(), any(), any(), any(), any(), any(), any(), any()) } returns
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

    // --- SOS hors ligne (envoi différé, sans doublon) ---

    private val sosMemorise = SosEnAttente("cle-1", "medical", -11.6, 27.4, null, "2026-10-25T10:00:00.000Z")

    @Test
    fun `envoi sans reseau - SOS memorise, envoi differe programme, etat EnAttenteReseau`() {
        coEvery { repo.creerAlerte(any(), any(), any(), any(), any(), any(), any(), any()) } returns
            AuthResult.Error("Connexion impossible. Vérifiez votre réseau, puis réessayez.", reseau = true)
        vm.setGpsPosition(-11.6, 27.4)

        vm.envoyerAlerte("chute")

        assertEquals(AlerteUiState.EnAttenteReseau, vm.uiState.value)
        assertNotNull(store.sos)
        assertEquals("chute", store.sos!!.description)
        verify { planificateur.planifier() }
    }

    @Test
    fun `la cle envoyee au serveur est celle du SOS memorise`() {
        val cle = slot<String>()
        coEvery { repo.creerAlerte(any(), any(), any(), any(), capture(cle), any(), any(), any()) } returns
            AuthResult.Error("hors ligne", reseau = true)
        vm.setGpsPosition(-11.6, 27.4)

        vm.envoyerAlerte(null)

        assertEquals(store.sos!!.cle, cle.captured)
    }

    @Test
    fun `envoi reussi - SOS efface, pas d'envoi differe`() {
        coEvery { repo.creerAlerte(any(), any(), any(), any(), any(), any(), any(), any()) } returns
            AuthResult.Success(alerteData())
        vm.setGpsPosition(-11.6, 27.4)

        vm.envoyerAlerte(null)

        assertNull(store.sos)
        verify(exactly = 0) { planificateur.planifier() }
    }

    @Test
    fun `refus du serveur - SOS efface, erreur affichee, pas de nouvel essai`() {
        coEvery { repo.creerAlerte(any(), any(), any(), any(), any(), any(), any(), any()) } returns
            AuthResult.Error("Vous avez déjà une alerte en cours.")
        vm.setGpsPosition(-11.6, 27.4)

        vm.envoyerAlerte(null)

        assertNull(store.sos)
        assertTrue(vm.uiState.value is AlerteUiState.Error)
        verify(exactly = 0) { planificateur.planifier() }
    }

    @Test
    fun `panne du serveur - SOS conserve et envoi differe programme`() {
        val api = mockk<ApiService>()
        coEvery { api.createAlerte(any(), any()) } returns Response.error(503, "".toResponseBody())
        val session = mockk<TokenManager> { every { getToken() } returns "tok" }
        vm = AlerteViewModel(AlerteRepository(api, session), store, planificateur)
        vm.setGpsPosition(-11.6, 27.4)

        vm.envoyerAlerte("chute")

        assertEquals("chute", store.sos?.description)
        assertEquals(AlerteUiState.EnAttenteReseau, vm.uiState.value)
        verify { planificateur.planifier() }
    }

    @Test
    fun `au relancement, un SOS en attente est reaffiche et son envoi reprogramme`() {
        store.sos = sosMemorise

        vm.restaurerAlerteActive()

        assertEquals(AlerteUiState.EnAttenteReseau, vm.uiState.value)
        verify { planificateur.planifier() }
        coVerify(exactly = 0) { repo.mesAlertes() }
    }

    @Test
    fun `annuler un SOS en attente - abandon local, aucun appel serveur`() {
        store.sos = sosMemorise
        vm.restaurerAlerteActive()

        vm.annuler()

        assertNull(store.sos)
        verify { planificateur.annuler() }
        coVerify(exactly = 0) { repo.annulerAlerte(any()) }
        assertEquals(AlerteUiState.Annulee, vm.uiState.value)
    }

    @Test
    fun `envoi differe abouti - l'alerte active est relue sur le serveur`() {
        store.sos = sosMemorise
        vm.restaurerAlerteActive()
        val active = AlerteHistorique("a7", "medical", "en_attente", -11.6, 27.4, null, null, null)
        coEvery { repo.mesAlertes() } returns AuthResult.Success(listOf(active))

        store.sos = null // le worker l'a effacé après succès
        vm.surFinEnvoiDiffere()

        assertEquals("a7", (vm.uiState.value as AlerteUiState.Active).alerte.id)
    }

    @Test
    fun `envoi differe refuse - le motif s'affiche meme sans notification`() {
        // Défaut corrigé : l'écran revenait à l'état initial sans rien dire au citoyen.
        store.sos = sosMemorise
        vm.restaurerAlerteActive()
        coEvery { repo.mesAlertes() } returns AuthResult.Success(emptyList())

        store.sos = null // le worker a effacé le SOS…
        store.noterRefus("Trop d'alertes envoyées en peu de temps.") // …et noté le refus
        vm.surFinEnvoiDiffere()

        assertEquals(
            AlerteUiState.RefusEnvoiDiffere("Trop d'alertes envoyées en peu de temps."),
            vm.uiState.value
        )
        assertNull(store.refus) // montré une seule fois
    }

    @Test
    fun `refus survenu application fermee - affiche a la reouverture, meme hors ligne`() {
        store.noterRefus("Session expirée")
        coEvery { repo.mesAlertes() } returns AuthResult.Error("Pas de réseau", reseau = true)

        vm.restaurerAlerteActive()

        assertEquals(AlerteUiState.RefusEnvoiDiffere("Session expirée"), vm.uiState.value)
    }

    @Test
    fun `refus mais une alerte est deja active - l'alerte active passe avant`() {
        store.noterRefus("Une alerte est déjà en cours")
        val active = AlerteHistorique("a9", "medical", "en_cours", -11.6, 27.4, null, null, null)
        coEvery { repo.mesAlertes() } returns AuthResult.Success(listOf(active))

        vm.restaurerAlerteActive()

        assertEquals("a9", (vm.uiState.value as AlerteUiState.Active).alerte.id)
        assertNull(store.refus)
    }

    @Test
    fun `sans refus note - l'ecran reste a l'etat initial`() {
        coEvery { repo.mesAlertes() } returns AuthResult.Success(emptyList())

        vm.restaurerAlerteActive()

        assertEquals(AlerteUiState.Idle, vm.uiState.value)
    }

    @Test
    fun `la reconnexion retrouve la prise en charge puis la cloture du meme SOS`() {
        val a = AlerteHistorique("a1", "medical", "en_attente", -11.6, 27.4, null, null)
        coEvery { repo.mesAlertes() } returns AuthResult.Success(listOf(a))
        vm.restaurerAlerteActive()
        for (statut in listOf("en_cours", "cloture")) {
            val maj = a.copy(statut = statut)
            coEvery { repo.mesAlertes() } returns AuthResult.Success(listOf(a.copy(id = "autre"), maj))
            vm.actualiserApresConnexion()
            assertEquals(maj, (vm.uiState.value as AlerteUiState.Active).alerte)
        }
    }

    @Test
    fun `la reconnexion laisse WorkManager terminer le SOS en attente`() {
        store.sos = SosEnAttente("cle", "medical", -11.6, 27.4, null, "2026-12-19T12:00:00Z")
        vm.restaurerAlerteActive()
        vm.actualiserApresConnexion()
        assertEquals(AlerteUiState.EnAttenteReseau, vm.uiState.value)
        coVerify(exactly = 0) { repo.mesAlertes() }
    }

    @Test
    fun `ecran ferme pendant l'envoi garde le SOS et programme son renvoi`() {
        val api = mockk<ApiService>()
        val session = mockk<TokenManager>(relaxed = true)
        every { session.getToken() } returns "tok"
        coEvery { api.createAlerte(any(), any()) } coAnswers { awaitCancellation() }
        vm = AlerteViewModel(AlerteRepository(api, session), store, planificateur)
        vm.setGpsPosition(-11.6, 27.4)
        vm.envoyerAlerte()

        vm.viewModelScope.cancel()

        assertNotNull(store.sos)
        verify(exactly = 1) { planificateur.planifier() }
    }
}
