package com.lushi.citoyenne

import android.content.Context
import android.content.Intent
import android.view.View
import android.widget.EditText
import android.widget.TextView
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.filters.LargeTest
import androidx.test.platform.app.InstrumentationRegistry
import com.lushi.citoyenne.data.local.TokenManager
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeFalse
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Tests instrumentés de l'écran de connexion. Indépendants du backend : on vérifie
 * la validation locale des champs (faite avant tout appel réseau).
 *
 * On n'utilise PAS Espresso : son moteur d'injection d'événements est incompatible
 * avec l'API récente de l'émulateur (API 37 → NoSuchMethodException
 * InputManager.getInstance). On pilote donc l'UI via [ActivityScenario.onActivity]
 * (performClick / setText, sur le thread principal) et on lit l'état des vues.
 */
@RunWith(AndroidJUnit4::class)
@LargeTest
class LoginActivityTest {

    private fun attendreUiStable() =
        InstrumentationRegistry.getInstrumentation().waitForIdleSync()

    /**
     * Avec une session ouverte, LoginActivity passe directement à MainActivity : ces tests
     * de l'écran de connexion n'ont alors pas d'objet. On les ignore plutôt que d'effacer
     * la session de l'appareil de test.
     */
    @Before
    fun exigerAucuneSession() {
        val contexte = InstrumentationRegistry.getInstrumentation().targetContext
        assumeFalse(
            "Session ouverte sur l'appareil : déconnectez-vous pour lancer ce test",
            TokenManager(contexte).isLoggedIn()
        )
    }

    private val contexte get() = InstrumentationRegistry.getInstrumentation().targetContext

    private fun connexion() = ActivityScenario.launch<LoginActivity>(
        Intent(contexte, LoginActivity::class.java)
    )

    private fun lancement() = ActivityScenario.launch<LoginActivity>(
        Intent(contexte, LoginActivity::class.java)
            .setAction(Intent.ACTION_MAIN)
            .addCategory(Intent.CATEGORY_LAUNCHER)
    )

    private fun premiereOuverture(test: () -> Unit) {
        val prefs = contexte.getSharedPreferences("LoginActivity", Context.MODE_PRIVATE)
        val cle = "intro_terminee"
        val avant = prefs.all[cle] as? Boolean
        prefs.edit().remove(cle).apply()
        try {
            test()
        } finally {
            val editeur = prefs.edit()
            if (avant == null) editeur.remove(cle) else editeur.putBoolean(cle, avant)
            editeur.apply()
        }
    }

    @Test
    fun introduction_conserve_etape_et_ne_revient_pas_apres_fin() = premiereOuverture {
        lancement().use { scenario ->
            scenario.onActivity { a ->
                assertEquals(a.getString(R.string.intro_titre_sos), a.findViewById<TextView>(R.id.titre).text)
                a.findViewById<View>(R.id.suivant).performClick()
            }
            scenario.recreate()
            scenario.onActivity { a ->
                val titre = a.findViewById<TextView>(R.id.titre)
                assertEquals(a.getString(R.string.intro_titre_suivi), titre.text)
                a.onBackPressedDispatcher.onBackPressed()
                assertEquals(a.getString(R.string.intro_titre_sos), titre.text)
                val suite = a.findViewById<View>(R.id.suivant)
                repeat(2) { suite.performClick() }
                assertEquals(a.getString(R.string.intro_titre_ville), titre.text)
                suite.performClick()
                assertTrue(a.findViewById<View>(R.id.btn_login).isShown)
            }
        }
        lancement().use { scenario ->
            scenario.onActivity { assertTrue(it.findViewById<View>(R.id.btn_login).isShown) }
        }
    }

    @Test
    fun passer_ouvre_la_connexion_et_memorise_le_choix() = premiereOuverture {
        lancement().use { scenario ->
            scenario.onActivity { a ->
                a.findViewById<View>(R.id.passer).performClick()
                assertTrue(a.findViewById<View>(R.id.btn_login).isShown)
            }
        }
        lancement().use { scenario ->
            scenario.onActivity { assertTrue(it.findViewById<View>(R.id.btn_login).isShown) }
        }
    }

    @Test
    fun champs_vides_affiche_une_erreur() {
        connexion().use { scenario ->
            scenario.onActivity { it.findViewById<View>(R.id.btn_login).performClick() }
            attendreUiStable()

            scenario.onActivity { a ->
                val err = a.findViewById<TextView>(R.id.tv_error)
                assertTrue("message d'erreur non visible", err.isShown)
                assertEquals(a.getString(R.string.error_fields), err.text.toString())
            }
        }
    }

    @Test
    fun email_seul_renseigne_affiche_encore_l_erreur() {
        connexion().use { scenario ->
            scenario.onActivity { a ->
                a.findViewById<EditText>(R.id.et_email).setText("citoyen@alerte.cd")
                a.findViewById<View>(R.id.btn_login).performClick()
            }
            attendreUiStable()

            scenario.onActivity { a ->
                assertTrue(a.findViewById<TextView>(R.id.tv_error).isShown)
            }
        }
    }
}
