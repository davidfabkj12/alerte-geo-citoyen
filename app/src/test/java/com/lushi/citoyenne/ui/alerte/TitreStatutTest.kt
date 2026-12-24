package com.lushi.citoyenne.ui.alerte

import com.lushi.citoyenne.R
import io.mockk.mockk
import org.junit.Assert.assertEquals
import org.junit.Test

class TitreStatutTest {

    @Test
    fun `SOS pas encore transmis - le titre ne parle pas d'alerte en cours`() {
        assertEquals(R.string.titre_sos_en_attente, titreStatut(AlerteUiState.EnAttenteReseau))
    }

    @Test
    fun `alerte recue - le titre reste Alerte en cours`() {
        assertEquals(R.string.titre_alerte_en_cours, titreStatut(AlerteUiState.Success(mockk(relaxed = true))))
        assertEquals(R.string.titre_alerte_en_cours, titreStatut(AlerteUiState.Active(mockk(relaxed = true))))
    }
}
