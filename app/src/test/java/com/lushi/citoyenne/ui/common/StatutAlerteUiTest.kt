package com.lushi.citoyenne.ui.common

import com.lushi.citoyenne.R
import org.junit.Assert.assertEquals
import org.junit.Test

class StatutAlerteUiTest {

    @Test
    fun `chaque statut connu a son libelle`() {
        assertEquals(R.string.statut_en_attente, StatutAlerteUi.libelle("en_attente"))
        assertEquals(R.string.statut_en_cours, StatutAlerteUi.libelle("en_cours"))
        assertEquals(R.string.statut_en_route, StatutAlerteUi.libelle("en_route"))
        assertEquals(R.string.statut_sur_place, StatutAlerteUi.libelle("sur_place"))
        assertEquals(R.string.statut_cloture, StatutAlerteUi.libelle("cloture"))
        assertEquals(R.string.statut_annulee, StatutAlerteUi.libelle("annulee"))
    }

    @Test
    fun `statut inconnu retombe sur en attente`() {
        assertEquals(R.string.statut_en_attente, StatutAlerteUi.libelle("zzz"))
        assertEquals(R.color.avertissement_texte, StatutAlerteUi.couleur("zzz"))
    }

    @Test
    fun `cloture et annulee partagent la couleur neutre`() {
        assertEquals(R.color.status_closed, StatutAlerteUi.couleur("cloture"))
        assertEquals(R.color.status_closed, StatutAlerteUi.couleur("annulee"))
    }
}
