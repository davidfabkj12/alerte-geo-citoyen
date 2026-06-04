package com.lushi.citoyenne

import android.Manifest
import android.view.View
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.filters.LargeTest
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.rule.GrantPermissionRule
import com.google.android.material.bottomnavigation.BottomNavigationView
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Tests instrumentés de la navigation principale (BottomNavigationView). Indépendants
 * du backend : on vérifie que chaque onglet rend bien sa vue clé, même si les
 * chargements réseau échouent. Permission de localisation accordée d'avance pour
 * éviter la boîte de dialogue système sur l'écran Alerte.
 *
 * Sans Espresso (incompatible API 37) : on change d'onglet via `selectedItemId`
 * (déclenche le listener installé par setupWithNavController) et on attend que la vue
 * cible du fragment soit attachée/visible en drainant le thread principal.
 */
@RunWith(AndroidJUnit4::class)
@LargeTest
class MainNavigationTest {

    @get:Rule
    val permission: GrantPermissionRule = GrantPermissionRule.grant(
        Manifest.permission.ACCESS_FINE_LOCATION,
        Manifest.permission.ACCESS_COARSE_LOCATION
    )

    private fun choisirOnglet(scenario: ActivityScenario<MainActivity>, itemId: Int) {
        scenario.onActivity {
            it.findViewById<BottomNavigationView>(R.id.bottom_nav).selectedItemId = itemId
        }
    }

    /** Attend (jusqu'à ~2,5 s) que la vue [viewId] soit présente et visible. */
    private fun attendreVueVisible(scenario: ActivityScenario<MainActivity>, viewId: Int) {
        val instr = InstrumentationRegistry.getInstrumentation()
        var visible = false
        repeat(25) {
            instr.waitForIdleSync()
            scenario.onActivity { a -> visible = a.findViewById<View>(viewId)?.isShown == true }
            if (visible) return
            Thread.sleep(100)
        }
        assertTrue("Vue $viewId non visible après attente", visible)
    }

    @Test
    fun demarrage_affiche_l_ecran_alerte() {
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            attendreVueVisible(scenario, R.id.btn_sos)
        }
    }

    @Test
    fun navigation_entre_les_onglets() {
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            choisirOnglet(scenario, R.id.nav_carte)
            attendreVueVisible(scenario, R.id.fab_recenter)

            choisirOnglet(scenario, R.id.nav_proches)
            attendreVueVisible(scenario, R.id.fab_ajouter)

            choisirOnglet(scenario, R.id.nav_profil)
            attendreVueVisible(scenario, R.id.tv_nom)

            choisirOnglet(scenario, R.id.nav_alerte)
            attendreVueVisible(scenario, R.id.btn_sos)
        }
    }
}
