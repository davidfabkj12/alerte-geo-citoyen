package com.lushi.citoyenne

import android.content.res.Configuration
import androidx.core.content.ContextCompat
import androidx.core.graphics.ColorUtils
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.lushi.citoyenne.ui.common.StatutAlerteUi
import com.lushi.citoyenne.ui.common.StatutProcheUi
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/** Texte des pastilles de statut et des onglets lisible sur son fond (WCAG AA, 4,5:1), de jour et de nuit. */
@RunWith(AndroidJUnit4::class)
class ContrasteTest {

    @Test
    fun pastilles_et_onglets_lisibles_dans_les_deux_themes() {
        val contexte = InstrumentationRegistry.getInstrumentation().targetContext
        val pastilles = listOf("en_attente", "en_cours", "en_route", "sur_place", "cloture", "annulee")
            .map { Triple(it, StatutAlerteUi.couleur(it), StatutAlerteUi.couleurFond(it)) } +
            Triple("invite", StatutProcheUi.couleur("invite"), StatutProcheUi.couleurFond("invite"))

        for (nuit in listOf(Configuration.UI_MODE_NIGHT_NO, Configuration.UI_MODE_NIGHT_YES)) {
            val config = Configuration(contexte.resources.configuration)
            config.uiMode = (config.uiMode and Configuration.UI_MODE_NIGHT_MASK.inv()) or nuit
            val theme = contexte.createConfigurationContext(config)
            for ((statut, texte, fond) in pastilles) {
                val contraste = ColorUtils.calculateContrast(
                    ContextCompat.getColor(theme, texte), ContextCompat.getColor(theme, fond)
                )
                assertTrue("$statut, mode $nuit : contraste $contraste", contraste >= 4.5)
            }
            val onglet = ContextCompat.getColorStateList(theme, R.color.bottom_nav_texte)!!
            for (etat in listOf(intArrayOf(android.R.attr.state_checked), intArrayOf())) {
                val contraste = ColorUtils.calculateContrast(
                    onglet.getColorForState(etat, 0), ContextCompat.getColor(theme, R.color.surface)
                )
                assertTrue("onglet ${etat.size}, mode $nuit : contraste $contraste", contraste >= 4.5)
            }
        }
    }
}
