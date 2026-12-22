package com.lushi.citoyenne

import android.Manifest
import android.widget.EditText
import androidx.lifecycle.ViewModelProvider
import androidx.navigation.fragment.NavHostFragment
import com.lushi.citoyenne.ui.disparitions.DeclarationModele
import com.lushi.citoyenne.ui.disparitions.Ville
import okhttp3.mockwebserver.SocketPolicy
import java.util.Date
import android.view.View
import android.widget.LinearLayout
import android.widget.TextView
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.rule.GrantPermissionRule
import com.google.android.material.bottomnavigation.BottomNavigationView
import com.lushi.citoyenne.data.local.TokenManager
import okhttp3.mockwebserver.MockResponse
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class DisparitionsParcoursTest {
    @get:Rule val localisation: GrantPermissionRule = GrantPermissionRule.grant(
        Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION)

    @Test fun villeEtFicheNonVerifieePuisFormulaireIncomplet() {
        val session = TokenManager(InstrumentationRegistry.getInstrumentation().targetContext)
        val avant = session.getToken()
        session.saveToken("test-local")
        ServeurSimule.reponse = { req ->
            val donnee = when (req.path) {
                "/api/villes/profil/me" -> """{"ville_id":"ville"}"""
                "/api/villes" -> """[{"id":"ville","nom":"Ville test"}]"""
                "/api/disparitions" -> """[{"id":"test","age":17,"prenom":"Noa","statut":"non_verifiee","dernier_lieu":"Parc"}]"""
                else -> null
            }
            donnee?.let { MockResponse().setBody("""{"data":${it}}""") }
        }
        try {
            ActivityScenario.launch(MainActivity::class.java).use { scenario ->
                scenario.onActivity { it.findViewById<BottomNavigationView>(R.id.bottom_nav).selectedItemId = R.id.nav_disparitions }
                attendre(scenario) {
                    val liste = it.findViewById<LinearLayout>(R.id.fiches)
                    val ville = it.findViewById<TextView>(R.id.choix_ville)
                    ville?.text?.contains("Ville test") == true && liste.childCount >= 2 &&
                        (liste.getChildAt(liste.childCount - 1) as TextView).text.contains("non encore vérifié")
                }
                scenario.onActivity { it.findViewById<View>(R.id.declarer).performClick() }
                attendre(scenario) { it.findViewById<View>(R.id.envoyer)?.isShown == true }
                scenario.onActivity {
                    it.findViewById<View>(R.id.envoyer).performClick()
                    val message = it.findViewById<TextView>(R.id.statut_envoi)
                    assertEquals(View.ACCESSIBILITY_LIVE_REGION_POLITE, message.accessibilityLiveRegion)
                    assertTrue(message.text.contains("ville"))
                }
            }
        } finally {
            ServeurSimule.reponse = null
            if (avant == null) session.clear() else session.saveToken(avant)
        }
    }

    @androidx.test.filters.SdkSuppress(minSdkVersion = 29)
    @Test fun reponsePerdueSansNouvelEnvoi() {
        val instr = InstrumentationRegistry.getInstrumentation()
        val contexte = instr.targetContext
        val session = TokenManager(contexte)
        val avant = session.getToken()
        session.saveToken("test-local")
        ServeurSimule.oublier()
        ServeurSimule.reponse = { req ->
            if (req.path == "/api/disparitions" && req.method == "POST") {
                MockResponse().setSocketPolicy(SocketPolicy.DISCONNECT_AFTER_REQUEST)
            } else null
        }
        try {
            ActivityScenario.launch(MainActivity::class.java).use { scenario ->
                scenario.onActivity { it.findViewById<BottomNavigationView>(R.id.bottom_nav).selectedItemId = R.id.nav_disparitions }
                attendre(scenario) { it.findViewById<View>(R.id.declarer)?.isShown == true }
                scenario.onActivity { it.findViewById<View>(R.id.declarer).performClick() }
                attendre(scenario) { it.findViewById<View>(R.id.envoyer)?.isShown == true }
                scenario.onActivity { a ->
                    val nav = a.supportFragmentManager.findFragmentById(R.id.nav_host_fragment) as NavHostFragment
                    val fragment = nav.childFragmentManager.primaryNavigationFragment!!
                    val modele = ViewModelProvider(fragment)[DeclarationModele::class.java]
                    modele.ville = Ville("ville", "Ville test")
                    modele.date = Date(1000000)
                    modele.portrait = byteArrayOf(1, 2, 3)
                    a.findViewById<EditText>(R.id.prenom).setText("Noa")
                    a.findViewById<EditText>(R.id.age).setText("17")
                    a.findViewById<EditText>(R.id.dernier_lieu).setText("Gare")
                    a.findViewById<EditText>(R.id.signalement).setText("Veste")
                    a.findViewById<EditText>(R.id.telephone_famille).setText("000000000")
                    a.findViewById<View>(R.id.envoyer).performClick()
                }
                instr.waitForIdleSync()
                scenario.onActivity {
                    val fenetre = android.view.inspector.WindowInspector.getGlobalWindowViews().single {
                        it.findViewById<View>(android.R.id.button1) != null
                    }
                    fenetre.findViewById<View>(android.R.id.button1).performClick()
                }
                attendre(scenario) { it.findViewById<TextView>(R.id.statut_envoi).text.contains("non confirmée") }
                assertEquals(1, ServeurSimule.requetes().count { it == "POST /api/disparitions" })
            }
        } finally {
            ServeurSimule.reponse = null
            if (avant == null) session.clear() else session.saveToken(avant)
        }
    }

    /** TalkBack lit le titre d'une fenêtre à son ouverture, pas son message : le titre dit si la fiche part tout de suite. */
    @Test fun titreDeVerificationSelonLAge() {
        val instr = InstrumentationRegistry.getInstrumentation()
        val contexte = instr.targetContext
        val session = TokenManager(contexte)
        val avant = session.getToken()
        session.saveToken("test-local")
        ServeurSimule.oublier()
        try {
            ActivityScenario.launch(MainActivity::class.java).use { scenario ->
                scenario.onActivity { it.findViewById<BottomNavigationView>(R.id.bottom_nav).selectedItemId = R.id.nav_disparitions }
                attendre(scenario) { it.findViewById<View>(R.id.declarer)?.isShown == true }
                scenario.onActivity { it.findViewById<View>(R.id.declarer).performClick() }
                attendre(scenario) { it.findViewById<View>(R.id.envoyer)?.isShown == true }
                fun titre(age: String): String {
                    var texte = ""
                    scenario.onActivity { a ->
                        val nav = a.supportFragmentManager.findFragmentById(R.id.nav_host_fragment) as NavHostFragment
                        val fragment = nav.childFragmentManager.primaryNavigationFragment!!
                        val modele = ViewModelProvider(fragment)[DeclarationModele::class.java]
                        modele.ville = Ville("ville", "Ville test")
                        modele.date = Date(1000000)
                        modele.portrait = byteArrayOf(1, 2, 3)
                        a.findViewById<EditText>(R.id.prenom).setText("Noa")
                        a.findViewById<EditText>(R.id.age).setText(age)
                        a.findViewById<EditText>(R.id.dernier_lieu).setText("Gare")
                        a.findViewById<EditText>(R.id.signalement).setText("Veste")
                        a.findViewById<EditText>(R.id.telephone_famille).setText("000000000")
                        a.findViewById<View>(R.id.envoyer).performClick()
                    }
                    instr.waitForIdleSync()
                    scenario.onActivity {
                        val fenetre = android.view.inspector.WindowInspector.getGlobalWindowViews().single {
                            it.findViewById<View>(android.R.id.button2) != null
                        }
                        texte = fenetre.findViewById<TextView>(androidx.appcompat.R.id.alertTitle).text.toString()
                        fenetre.findViewById<View>(android.R.id.button2).performClick()
                    }
                    instr.waitForIdleSync()
                    return texte
                }
                assertEquals(contexte.getString(R.string.disparition_envoi_mineur, "Ville test"), titre("17"))
                assertEquals(contexte.getString(R.string.disparition_envoi_adulte, "Ville test"), titre("18"))
                assertEquals(0, ServeurSimule.requetes().count { it == "POST /api/disparitions" })
            }
        } finally {
            if (avant == null) session.clear() else session.saveToken(avant)
        }
    }

    private fun attendre(scenario: ActivityScenario<MainActivity>, condition: (MainActivity) -> Boolean) {
        repeat(80) {
            var ok = false
            scenario.onActivity { ok = condition(it) }
            if (ok) return
            Thread.sleep(100)
        }
        fail("Écran attendu absent")
    }
}
