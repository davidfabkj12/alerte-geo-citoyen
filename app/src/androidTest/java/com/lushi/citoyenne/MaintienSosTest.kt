package com.lushi.citoyenne

import android.Manifest
import android.animation.ValueAnimator
import android.os.SystemClock
import android.view.MotionEvent
import android.view.View
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.filters.LargeTest
import androidx.test.filters.SdkSuppress
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.rule.GrantPermissionRule
import com.lushi.citoyenne.data.network.ApiClient
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Le SOS tactile exige un maintien de 3 s, y compris quand les animations sont désactivées
 * (échelle de durée à 0). L'anneau de progression sert de témoin :
 * il reste visible pendant le maintien et disparaît dès que l'envoi est déclenché.
 *
 * Les requêtes vont au [ServeurSimule] démarré par [ServeurSimuleRunner] : un envoi
 * déclenché par ces tests n'atteint jamais le serveur de local.properties, même si
 * l'appareil garde une session ouverte et connaît sa position.
 */
@RunWith(AndroidJUnit4::class)
@LargeTest
@SdkSuppress(minSdkVersion = 26)
class MaintienSosTest {

    @get:Rule
    val permission: GrantPermissionRule = GrantPermissionRule.grant(
        Manifest.permission.ACCESS_FINE_LOCATION,
        Manifest.permission.ACCESS_COARSE_LOCATION
    )

    private val instr = InstrumentationRegistry.getInstrumentation()
    private var echelleInitiale = "null"

    private fun shell(commande: String): String =
        instr.uiAutomation.executeShellCommand(commande).use { fd ->
            android.os.ParcelFileDescriptor.AutoCloseInputStream(fd).bufferedReader().readText().trim()
        }

    /** À appeler une fois l'écran ouvert : le processus ne suit l'échelle qu'avec une fenêtre active. */
    private fun echelleAnimations(valeur: Float) {
        shell("settings put global animator_duration_scale $valeur")
        val attendu = valeur > 0f
        repeat(50) {
            if (ValueAnimator.areAnimatorsEnabled() == attendu) return
            Thread.sleep(100)
        }
        assertEquals("Échelle d'animation non appliquée", attendu, ValueAnimator.areAnimatorsEnabled())
    }

    @Before
    fun preparer() {
        assertEquals(
            "L'API doit viser le serveur simulé",
            ServeurSimule.url, ApiClient.retrofit.baseUrl().toString()
        )
        ServeurSimule.oublier()
        echelleInitiale = shell("settings get global animator_duration_scale")
    }

    private fun alertesRecues() = ServeurSimule.requetes().count { it == "POST /api/alertes" }

    @After
    fun restaurerEchelle() {
        if (echelleInitiale == "null" || echelleInitiale.isBlank()) {
            shell("settings delete global animator_duration_scale")
        } else {
            shell("settings put global animator_duration_scale $echelleInitiale")
        }
    }

    private fun attendreSos(scenario: ActivityScenario<MainActivity>) {
        var visible = false
        repeat(25) {
            instr.waitForIdleSync()
            scenario.onActivity { a -> visible = a.findViewById<View>(R.id.btn_sos)?.isShown == true }
            if (visible) return
            Thread.sleep(100)
        }
        assertTrue("Bouton SOS non visible", visible)
    }

    private fun toucher(scenario: ActivityScenario<MainActivity>, action: Int, debut: Long) {
        scenario.onActivity { a ->
            val sos = a.findViewById<View>(R.id.btn_sos)
            val evenement = MotionEvent.obtain(
                debut, SystemClock.uptimeMillis(), action, sos.width / 2f, sos.height / 2f, 0
            )
            sos.dispatchTouchEvent(evenement)
            evenement.recycle()
        }
    }

    private fun anneauVisible(scenario: ActivityScenario<MainActivity>): Boolean {
        instr.waitForIdleSync()
        var visible = false
        scenario.onActivity { a -> visible = a.findViewById<View>(R.id.progress_sos).visibility == View.VISIBLE }
        return visible
    }

    /** Appuie [dureeMs], vérifie l'anneau encore actif, puis relâche. */
    private fun relachementAnticipe(echelle: Float, dureeMs: Long) {
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            attendreSos(scenario)
            echelleAnimations(echelle)
            scenario.onActivity { a -> a.findViewById<View>(R.id.btn_sos).isEnabled = true }
            val debut = SystemClock.uptimeMillis()
            toucher(scenario, MotionEvent.ACTION_DOWN, debut)
            Thread.sleep(dureeMs)
            assertTrue("Envoi déclenché avant 3 s de maintien", anneauVisible(scenario))
            toucher(scenario, MotionEvent.ACTION_UP, debut)
            assertTrue("Anneau encore visible après relâchement", !anneauVisible(scenario))
            assertEquals("Alerte reçue par le serveur simulé", 0, alertesRecues())
        }
    }

    @Test
    fun relachement_a_1_s_sans_animations_n_envoie_rien() {
        relachementAnticipe(0f, 1_000)
    }

    @Test
    fun relachement_a_2_5_s_avec_animations_n_envoie_rien() {
        relachementAnticipe(1f, 2_500)
    }

    @Test
    fun maintien_de_3_s_sans_animations_declenche_l_envoi() {
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            attendreSos(scenario)
            echelleAnimations(0f)
            scenario.onActivity { a -> a.findViewById<View>(R.id.btn_sos).isEnabled = true }
            val debut = SystemClock.uptimeMillis()
            toucher(scenario, MotionEvent.ACTION_DOWN, debut)
            Thread.sleep(3_500)
            // Doigt toujours posé : seul un déclenchement masque l'anneau.
            assertTrue("Aucun envoi après 3,5 s de maintien", !anneauVisible(scenario))
            toucher(scenario, MotionEvent.ACTION_UP, debut)
        }
    }
}
