package com.lushi.citoyenne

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

    @Test
    fun champs_vides_affiche_une_erreur() {
        ActivityScenario.launch(LoginActivity::class.java).use { scenario ->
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
        ActivityScenario.launch(LoginActivity::class.java).use { scenario ->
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
