package com.lushi.citoyenne.ui.alerte

import io.mockk.mockk
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AnnulationSosTest {

    @Test
    fun `alerte envoyee, retrouvee ou en attente de reseau - confirmation demandee`() {
        assertTrue(annulationAConfirmer(AlerteUiState.Success(mockk(relaxed = true))))
        assertTrue(annulationAConfirmer(AlerteUiState.Active(mockk(relaxed = true))))
        assertTrue(annulationAConfirmer(AlerteUiState.EnAttenteReseau))
    }

    @Test
    fun `echec d'envoi - le bouton Fermer ferme sans confirmation`() {
        assertFalse(annulationAConfirmer(AlerteUiState.Error("Position GPS non disponible")))
        assertFalse(annulationAConfirmer(AlerteUiState.RefusEnvoiDiffere("Trop d'alertes")))
    }

    @Test
    fun `aucune alerte a annuler - pas de confirmation`() {
        for (etat in listOf(
            null, AlerteUiState.Idle, AlerteUiState.Loading,
            AlerteUiState.Annulation, AlerteUiState.Annulee
        )) {
            assertFalse(etat.toString(), annulationAConfirmer(etat))
        }
    }
}
