package com.lushi.citoyenne

import com.lushi.citoyenne.ui.disparitions.Fiche
import com.lushi.citoyenne.ui.disparitions.formulaire
import org.junit.Assert.*
import org.junit.Test

class DisparitionsTest {
    private val fiche = Fiche("id", "Test", 17, "non_verifiee", "veste", "parc", "", "000", "111", "222")

    @Test fun mineurNonVerifieUrgencesUniquement() {
        assertEquals(listOf("Urgences" to "000"), fiche.contacts())
        assertTrue(fiche.copy(statut = "en_attente").contacts().isEmpty())
    }

    @Test fun validationAutoriseLesContactsConfirmes() {
        assertEquals(listOf("Famille" to "111", "Organisation" to "222"), fiche.copy(statut = "validee").contacts())
        assertEquals(1, fiche.copy(statut = "validee", telephone_organisation = null).contacts().size)
    }

    @Test fun multipartSansCheminLocal() {
        val corps = formulaire(mapOf("age" to "17", "prenom" to "Test"), byteArrayOf(1, 2, 3))
        assertEquals(3, corps.size)
        assertEquals("form-data; name=\"photo\"; filename=\"portrait\"", corps.part(2).headers?.get("Content-Disposition"))
        assertEquals(3L, corps.part(2).body.contentLength())
    }
}
