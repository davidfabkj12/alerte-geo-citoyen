package com.lushi.citoyenne

import android.Manifest
import android.os.ParcelFileDescriptor
import android.view.View
import android.widget.TextView
import androidx.core.widget.doAfterTextChanged
import androidx.lifecycle.ViewModelProvider
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import com.lushi.citoyenne.ui.alerte.AlerteViewModel
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.filters.LargeTest
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.rule.GrantPermissionRule
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Localisation du téléphone coupée, permissions accordées : le SOS reste inactif et l'écran
 * dit pourquoi, avec un bouton vers les réglages. Le test coupe la localisation de l'appareil
 * puis la rétablit, même en cas d'échec.
 */
@RunWith(AndroidJUnit4::class)
@LargeTest
class LocalisationSosTest {

    @get:Rule
    val permission: GrantPermissionRule = GrantPermissionRule.grant(
        Manifest.permission.ACCESS_FINE_LOCATION,
        Manifest.permission.ACCESS_COARSE_LOCATION
    )

    private val instr = InstrumentationRegistry.getInstrumentation()

    private fun shell(commande: String) {
        ParcelFileDescriptor.AutoCloseInputStream(instr.uiAutomation.executeShellCommand(commande))
            .use { it.readBytes() }
    }

    @Before
    fun couperLocalisation() = shell("cmd location set-location-enabled false")

    @After
    fun retablirLocalisation() = shell("cmd location set-location-enabled true")

    @Test
    fun localisation_coupee_desactive_le_sos_et_propose_de_l_activer() {
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            var action: TextView? = null
            repeat(50) {
                instr.waitForIdleSync()
                scenario.onActivity { a ->
                    action = a.findViewById<TextView>(R.id.btn_action_localisation).takeIf { it.isShown }
                }
                if (action != null) return@repeat
                Thread.sleep(100)
            }
            scenario.onActivity { a ->
                assertTrue("Action de localisation absente", action != null)
                assertEquals(a.getString(R.string.loc_action_activer), action!!.text.toString())
                assertEquals(
                    a.getString(R.string.loc_desactivee),
                    a.findViewById<TextView>(R.id.tv_gps_status).text.toString()
                )
                assertFalse("SOS actif sans position", a.findViewById<View>(R.id.btn_sos).isEnabled)
            }
        }
    }

    @Test
    fun position_conservee_vieillit_puis_est_remplacee_sans_bloquer_le_sos() {
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            lateinit var modele: AlerteViewModel
            val vieillissement = CountDownLatch(1)
            val messageAncien = instr.targetContext.getString(R.string.loc_position_ancienne, 2)
            val consigne = instr.targetContext.getString(R.string.sos_hint)
            fun verifier(a: MainActivity, avis: String?) {
                val texte = a.findViewById<TextView>(R.id.tv_sos_hint)
                assertTrue("Consigne masquée", texte.visibility == View.VISIBLE)
                assertEquals(listOfNotNull(consigne, avis).joinToString("\n"), texte.text.toString())
                assertEquals("Encadré sans action possible", View.GONE,
                    a.findViewById<View>(R.id.card_localisation).visibility)
                assertTrue("SOS désactivé", a.findViewById<View>(R.id.btn_sos).isEnabled)
            }

            scenario.onActivity { a ->
                val host = a.supportFragmentManager.findFragmentById(R.id.nav_host_fragment)!!
                val fragment = host.childFragmentManager.primaryNavigationFragment!!
                modele = ViewModelProvider(fragment)[AlerteViewModel::class.java]
                a.findViewById<TextView>(R.id.tv_sos_hint).doAfterTextChanged {
                    if (it?.endsWith(messageAncien) == true) vieillissement.countDown()
                }
                modele.setGpsPosition(0.0, 0.0, mesureeA = System.currentTimeMillis() - 119_000)
                verifier(a, null)
            }
            assertTrue("Position non actualisée sans nouveau point", vieillissement.await(8, TimeUnit.SECONDS))
            scenario.onActivity { a ->
                verifier(a, messageAncien)
                modele.setGpsPosition(0.0, 0.0)
                verifier(a, a.getString(R.string.loc_age_inconnu))
                modele.setGpsPosition(0.0, 0.0, mesureeA = System.currentTimeMillis())
                verifier(a, null)
            }
        }
    }
}
