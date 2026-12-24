package com.lushi.citoyenne

import android.Manifest
import android.os.ParcelFileDescriptor
import android.view.View
import android.widget.TextView
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.rule.GrantPermissionRule
import com.google.android.material.bottomnavigation.BottomNavigationView
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** Localisation coupée : la carte le dit, au lieu d'annoncer une recherche qui n'aboutira pas. */
@RunWith(AndroidJUnit4::class)
class CartePositionTest {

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
    fun localisation_coupee_n_annonce_pas_une_recherche_sans_fin() {
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            scenario.onActivity {
                it.findViewById<BottomNavigationView>(R.id.bottom_nav).selectedItemId = R.id.nav_carte
            }
            instr.waitForIdleSync()
            scenario.onActivity { a ->
                assertEquals(View.VISIBLE, a.findViewById<View>(R.id.card_position).visibility)
                assertEquals(
                    a.getString(R.string.error_gps),
                    a.findViewById<TextView>(R.id.tv_etat_position).text.toString()
                )
                assertEquals(View.GONE, a.findViewById<View>(R.id.progress_carte_gps).visibility)
            }
        }
    }
}
