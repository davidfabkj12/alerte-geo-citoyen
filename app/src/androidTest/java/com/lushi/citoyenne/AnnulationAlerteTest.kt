package com.lushi.citoyenne

import android.Manifest
import android.view.View
import android.view.accessibility.AccessibilityNodeInfo
import android.view.inspector.WindowInspector
import android.widget.Button
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.filters.LargeTest
import androidx.test.filters.SdkSuppress
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.rule.GrantPermissionRule
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Après un échec d'envoi, le bouton de la carte affiche « Fermer » : aucune alerte n'est
 * partie, il ferme donc la carte sans demander de confirmation. L'envoi échoue toujours
 * ici : le [ServeurSimule] refuse le SOS, et sans session ou sans position l'application
 * affiche aussi une erreur. Le cas d'une vraie alerte, qui demande confirmation, est
 * couvert par AnnulationSosTest (tests unitaires) et par un parcours avec serveur réel.
 */
@RunWith(AndroidJUnit4::class)
@LargeTest
@SdkSuppress(minSdkVersion = 29)
class AnnulationAlerteTest {

    @get:Rule
    val permission: GrantPermissionRule = GrantPermissionRule.grant(
        Manifest.permission.ACCESS_FINE_LOCATION,
        Manifest.permission.ACCESS_COARSE_LOCATION
    )

    private val instr = InstrumentationRegistry.getInstrumentation()

    private fun fenetreDeDialogue(): View? =
        WindowInspector.getGlobalWindowViews().singleOrNull {
            it.findViewById<View>(android.R.id.button1) != null
        }

    /** Attend (jusqu'à ~5 s) que [condition] soit vraie sur le thread principal. */
    private fun attendre(
        scenario: ActivityScenario<MainActivity>,
        message: String,
        condition: (MainActivity) -> Boolean
    ) {
        var ok = false
        repeat(50) {
            instr.waitForIdleSync()
            scenario.onActivity { ok = condition(it) }
            if (ok) return
            Thread.sleep(100)
        }
        assertTrue(message, ok)
    }

    @Test
    fun fermer_apres_un_echec_d_envoi_ne_demande_pas_de_confirmation() {
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            attendre(scenario, "Bouton SOS non visible") {
                it.findViewById<View>(R.id.btn_sos)?.isShown == true
            }
            // Envoi par le clic accessible, puis validation de la confirmation du SOS.
            scenario.onActivity { a ->
                val sos = a.findViewById<View>(R.id.btn_sos)
                sos.isEnabled = true
                assertTrue(sos.performAccessibilityAction(AccessibilityNodeInfo.ACTION_CLICK, null))
            }
            instr.waitForIdleSync()
            scenario.onActivity { a ->
                val confirmer = fenetreDeDialogue()!!.findViewById<Button>(android.R.id.button1)
                assertEquals(a.getString(R.string.sos_confirmation_envoyer), confirmer.text)
                assertTrue(confirmer.performClick())
            }
            attendre(scenario, "Échec d'envoi non affiché") { a ->
                a.findViewById<Button>(R.id.btn_annuler).let {
                    it.isShown && it.text == a.getString(R.string.fermer)
                }
            }
            scenario.onActivity { a -> assertTrue(a.findViewById<View>(R.id.btn_annuler).performClick()) }
            instr.waitForIdleSync()
            scenario.onActivity { a ->
                assertTrue("Confirmation affichée pour un simple « Fermer »", fenetreDeDialogue() == null)
            }
            attendre(scenario, "Carte toujours affichée après « Fermer »") { a ->
                a.findViewById<View>(R.id.card_statut).visibility == View.GONE
            }
        }
    }
}
