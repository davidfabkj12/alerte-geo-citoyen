package com.lushi.citoyenne

import android.Manifest
import android.view.View
import android.view.accessibility.AccessibilityNodeInfo
import android.view.inspector.WindowInspector
import androidx.test.filters.SdkSuppress
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.filters.LargeTest
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.rule.GrantPermissionRule
import com.google.android.material.bottomnavigation.BottomNavigationView
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Assert.assertEquals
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
            scenario.onActivity { activity ->
                val statut = activity.findViewById<View>(R.id.tv_alerte_statut)
                assertEquals(View.ACCESSIBILITY_LIVE_REGION_POLITE, statut.accessibilityLiveRegion)
            }
        }
    }

    @Test
    @SdkSuppress(minSdkVersion = 29)
    fun clic_accessible_du_sos_demande_confirmation_et_permet_annulation() {
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            attendreVueVisible(scenario, R.id.btn_sos)
            scenario.onActivity { a ->
                val sos = a.findViewById<View>(R.id.btn_sos)
                // Le GPS peut manquer sur la machine de test. Ne jamais valider l'envoi.
                sos.isEnabled = true
                assertTrue(sos.performAccessibilityAction(AccessibilityNodeInfo.ACTION_CLICK, null))
            }
            InstrumentationRegistry.getInstrumentation().waitForIdleSync()
            scenario.onActivity { a ->
                val fenetre = WindowInspector.getGlobalWindowViews().single {
                    it.findViewById<View>(android.R.id.button1) != null
                }
                val confirmer = fenetre.findViewById<android.widget.Button>(android.R.id.button1)
                assertTrue(confirmer.text == a.getString(R.string.sos_confirmation_envoyer))
                assertTrue(fenetre.findViewById<View>(android.R.id.button2).performClick())
            }
            InstrumentationRegistry.getInstrumentation().waitForIdleSync()
            scenario.onActivity {
                assertTrue(WindowInspector.getGlobalWindowViews().none { vue ->
                    vue.findViewById<View>(android.R.id.button1) != null
                })
            }
        }
    }

    @Test
    fun chaque_onglet_affiche_son_libelle_entier_sous_son_icone() {
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            attendreVueVisible(scenario, R.id.bottom_nav)
            scenario.onActivity { a ->
                val barre = a.findViewById<BottomNavigationView>(R.id.bottom_nav)
                for (i in 0 until barre.menu.size()) {
                    val item = barre.menu.getItem(i)
                    val onglet = barre.findViewById<View>(item.itemId)
                    val libelle = listOf(
                        com.google.android.material.R.id.navigation_bar_item_small_label_view,
                        com.google.android.material.R.id.navigation_bar_item_large_label_view
                    ).map { onglet.findViewById<android.widget.TextView>(it) }.single { it.isShown }
                    assertEquals(item.title.toString(), libelle.text.toString())
                    assertEquals("${item.title} coupé", 0, libelle.layout.getEllipsisCount(0))
                    val icone = onglet.findViewById<View>(
                        com.google.android.material.R.id.navigation_bar_item_icon_container
                    )
                    val (basIcone, hautLibelle) = IntArray(2).let { p ->
                        icone.getLocationInWindow(p)
                        val bas = p[1] + icone.height
                        libelle.getLocationInWindow(p)
                        bas to p[1]
                    }
                    assertTrue("${item.title} chevauche son icône", hautLibelle >= basIcone)
                }
            }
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

    @Test
    fun recentrer_reste_au_dessus_de_la_fiche_secouriste() {
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            choisirOnglet(scenario, R.id.nav_carte)
            attendreVueVisible(scenario, R.id.fab_recenter)
            scenario.onActivity {
                it.findViewById<View>(R.id.card_secouriste).visibility = View.VISIBLE
                it.findViewById<android.widget.TextView>(R.id.tv_secouriste_nom).text =
                    "Équipe de secours du centre de coordination de quartier"
            }
            attendreVueVisible(scenario, R.id.btn_appeler_secouriste)
            scenario.onActivity {
                val fiche = android.graphics.Rect()
                val bouton = android.graphics.Rect()
                assertTrue(it.findViewById<View>(R.id.card_secouriste).getGlobalVisibleRect(fiche))
                assertTrue(it.findViewById<View>(R.id.fab_recenter).getGlobalVisibleRect(bouton))
                assertTrue("Recentrer $bouton recouvre la fiche $fiche", bouton.bottom <= fiche.top)
            }
        }
    }
}
