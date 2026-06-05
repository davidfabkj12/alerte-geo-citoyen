package com.lushi.citoyenne  // ← ton package exact

import android.content.Intent
import android.os.Bundle
import android.view.View
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.updatePadding
import androidx.navigation.fragment.NavHostFragment
import androidx.navigation.ui.setupWithNavController
import com.lushi.citoyenne.data.local.TokenManager
import com.lushi.citoyenne.data.network.MqttManager
import com.lushi.citoyenne.data.network.NetworkMonitor
import com.lushi.citoyenne.data.network.SessionManager
import com.lushi.citoyenne.databinding.ActivityMainBinding

class MainActivity : AppCompatActivity() {

    private lateinit var binding: ActivityMainBinding

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityMainBinding.inflate(layoutInflater)
        setContentView(binding.root)

        val navHostFragment = supportFragmentManager
            .findFragmentById(R.id.nav_host_fragment) as NavHostFragment
        val navController = navHostFragment.navController

        binding.bottomNav.setupWithNavController(navController)

        // Edge-to-edge (targetSdk 35) : on repousse le contenu sous la barre de statut
        // et la barre de nav au-dessus de la barre de gestes, sur tous les appareils.
        // L'inset du haut va sur la racine pour que le bandeau hors-ligne (1er enfant)
        // s'affiche sous la barre de statut, pas dessous.
        ViewCompat.setOnApplyWindowInsetsListener(binding.root) { v, insets ->
            val bars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            v.updatePadding(top = bars.top)
            insets
        }
        ViewCompat.setOnApplyWindowInsetsListener(binding.bottomNav) { v, insets ->
            val bars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            v.updatePadding(bottom = bars.bottom)
            insets
        }

        // Bandeau hors-ligne global piloté par la connectivité système.
        NetworkMonitor.demarrer(this)
        NetworkMonitor.enLigne.observe(this) { enLigne ->
            binding.offlineBanner.visibility = if (enLigne) View.GONE else View.VISIBLE
        }

        // Session expirée / compte suspendu (401 sur une requête authentifiée) :
        // on déconnecte et on revient à l'écran de login.
        SessionManager.expiree.observe(this) { expiree ->
            if (expiree) {
                SessionManager.consommer()
                deconnecterSession()
            }
        }

        // Ouvre la connexion temps réel pour recevoir les mises à jour d'alertes.
        // Idempotent : une rotation d'écran ne relance pas la connexion.
        TokenManager(this).getUserId()?.let { MqttManager.connecter(it) }
    }

    /** Ferme la session (MQTT + token) et renvoie à l'écran de login. */
    private fun deconnecterSession() {
        MqttManager.deconnecter()
        TokenManager(this).clear()
        Toast.makeText(this, R.string.session_expiree, Toast.LENGTH_LONG).show()
        startActivity(
            Intent(this, LoginActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)
        )
        finish()
    }
}