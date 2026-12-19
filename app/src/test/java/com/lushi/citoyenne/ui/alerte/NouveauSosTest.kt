package com.lushi.citoyenne.ui.alerte

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class NouveauSosTest {

    @Test
    fun `aucune alerte suivie - SOS permis`() {
        assertTrue(nouveauSosPermis(null))
    }

    @Test
    fun `alerte en cours, du depot a l'arrivee du secouriste - SOS bloque`() {
        for (statut in listOf("en_attente", "en_cours", "en_route", "sur_place")) {
            assertFalse(statut, nouveauSosPermis(statut))
        }
    }

    @Test
    fun `alerte terminee - SOS de nouveau permis`() {
        assertTrue(nouveauSosPermis("cloture"))
        assertTrue(nouveauSosPermis("annulee"))
    }
}
