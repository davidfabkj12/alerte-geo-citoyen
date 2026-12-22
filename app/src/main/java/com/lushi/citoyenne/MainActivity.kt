package com.lushi.citoyenne

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.view.View
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.updatePadding
import androidx.lifecycle.lifecycleScope
import androidx.navigation.fragment.NavHostFragment
import androidx.navigation.ui.setupWithNavController
import com.lushi.citoyenne.data.local.TokenManager
import com.lushi.citoyenne.ui.disparitions.NotificationsDisparitions
import com.lushi.citoyenne.data.network.ApiClient
import com.lushi.citoyenne.data.network.ApiService
import com.lushi.citoyenne.data.network.MqttManager
import com.lushi.citoyenne.data.network.NetworkMonitor
import com.lushi.citoyenne.data.network.SessionManager
import com.lushi.citoyenne.data.repository.AuthRepository
import com.lushi.citoyenne.databinding.ActivityMainBinding
import kotlinx.coroutines.launch

class MainActivity : AppCompatActivity() {

    companion object {
        /** Extra d'Intent : ouvrir directement l'onglet Carte (tap sur une notif de proche). */
        const val EXTRA_OUVRIR_CARTE = "ouvrir_carte"
    }

    private lateinit var binding: ActivityMainBinding

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityMainBinding.inflate(layoutInflater)
        setContentView(binding.root)

        val navHostFragment = supportFragmentManager
            .findFragmentById(R.id.nav_host_fragment) as NavHostFragment
        val navController = navHostFragment.navController

        binding.bottomNav.setupWithNavController(navController)

        // La recherche de proches est une page plein écran : on masque la barre du bas.
        navController.addOnDestinationChangedListener { _, destination, _ ->
            binding.bottomNav.visibility =
                if (destination.id == R.id.nav_recherche_proche || destination.id == R.id.declaration) View.GONE else View.VISIBLE
        }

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
            // Réseau revenu : reconnexion temps réel immédiate.
            if (enLigne) MqttManager.reseauRetabli()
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
        connecterTempsReel()

        demanderPermissionNotifications()
        NotificationsDisparitions.synchroniser(this)
        gererIntent(intent)
    }

    /**
     * Connexion MQTT avec les identifiants personnels du citoyen : ceux reçus au
     * login, sinon demandés au backend (session ouverte avant leur mise en place).
     * Sans identifiants personnels (broker en ligne à compte partagé), repli sur la
     * configuration.
     */
    private fun connecterTempsReel() {
        val tokenManager = TokenManager(this)
        val uid = tokenManager.getUserId() ?: return
        val dejaRecus = tokenManager.getMqttIdentifiants()
        if (dejaRecus != null) {
            MqttManager.connecter(this, uid, dejaRecus)
            return
        }
        lifecycleScope.launch {
            val repo = AuthRepository(ApiClient.retrofit.create(ApiService::class.java), tokenManager)
            MqttManager.connecter(this@MainActivity, uid, repo.identifiantsMqtt())
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        gererIntent(intent)
    }

    /** Ouvre l'onglet Carte si l'app a été lancée via une notification d'alerte d'un proche. */
    private fun gererIntent(intent: Intent?) {
        if (intent?.getBooleanExtra("disparitions", false) == true) {
            intent.removeExtra("disparitions")
            binding.bottomNav.selectedItemId = R.id.nav_disparitions
        }
        if (intent?.getBooleanExtra(EXTRA_OUVRIR_CARTE, false) == true) {
            binding.bottomNav.selectedItemId = R.id.nav_carte
        }
    }

    private val permissionNotifLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { /* refus possible : les alertes des proches ne s'afficheront pas, sans planter */ }

    /** Demande POST_NOTIFICATIONS (Android 13+) pour afficher les alertes des proches. */
    private fun demanderPermissionNotifications() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS)
            != PackageManager.PERMISSION_GRANTED
        ) {
            permissionNotifLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }

    /** Ferme la session (MQTT + token) et renvoie à l'écran de login. */
    private fun deconnecterSession() {
        MqttManager.deconnecter()
        TokenManager(this).clear()
        NotificationsDisparitions.synchroniser(this, effacer = true)
        Toast.makeText(this, R.string.session_expiree, Toast.LENGTH_LONG).show()
        startActivity(
            Intent(this, LoginActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)
        )
        finish()
    }
}