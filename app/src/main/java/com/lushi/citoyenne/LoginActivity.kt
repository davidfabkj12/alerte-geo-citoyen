package com.lushi.citoyenne

import android.content.Intent
import android.os.Bundle
import android.view.View
import androidx.activity.OnBackPressedCallback
import androidx.appcompat.app.AppCompatActivity
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.lifecycle.lifecycleScope
import com.lushi.citoyenne.data.local.TokenManager
import com.lushi.citoyenne.data.network.ApiClient
import com.lushi.citoyenne.data.repository.AuthRepository
import com.lushi.citoyenne.data.repository.AuthResult
import com.lushi.citoyenne.databinding.ActivityLoginBinding
import com.lushi.citoyenne.databinding.BienvenueBinding
import kotlinx.coroutines.launch

class LoginActivity : AppCompatActivity() {

    private lateinit var binding: ActivityLoginBinding
    private lateinit var repository: AuthRepository
    private lateinit var tokenManager: TokenManager

    override fun onCreate(savedInstanceState: Bundle?) {
        // Doit précéder super.onCreate : bascule du thème splash vers le thème normal.
        installSplashScreen()
        super.onCreate(savedInstanceState)
        tokenManager = TokenManager(this)
        if (tokenManager.isLoggedIn()) {
            goToMain()
            return
        }

        // Une redirection interne après déconnexion affiche toujours le formulaire.
        if (intent.action == Intent.ACTION_MAIN && !getPreferences(MODE_PRIVATE).getBoolean(INTRO_TERMINEE, false)) {
            afficherBienvenue(savedInstanceState?.getInt(ETAPE) ?: 0)
        } else {
            afficherConnexion()
        }
    }

    private var etape = 0

    override fun onSaveInstanceState(outState: Bundle) {
        outState.putInt(ETAPE, etape)
        super.onSaveInstanceState(outState)
    }

    private fun afficherBienvenue(depart: Int) {
        val vue = BienvenueBinding.inflate(layoutInflater)
        setContentView(vue.root)
        val retour = object : OnBackPressedCallback(false) {
            override fun handleOnBackPressed() {
                vue.precedent.performClick()
            }
        }
        onBackPressedDispatcher.addCallback(this, retour)

        fun afficher(index: Int) {
            etape = index
            val page = pages[index]
            vue.illustration.setImageResource(page.icone)
            vue.etape.text = getString(R.string.intro_etape, index + 1, pages.size)
            vue.titre.setText(page.titre)
            vue.explication.setText(page.texte)
            vue.precedent.visibility = if (index > 0) View.VISIBLE else View.INVISIBLE
            retour.isEnabled = index > 0
            vue.suivant.setText(if (index == pages.lastIndex) R.string.intro_fin else R.string.intro_suite)
            vue.root.scrollTo(0, 0)
            androidx.core.view.ViewCompat.setAccessibilityPaneTitle(vue.root, vue.titre.text)
        }

        fun terminer() {
            retour.remove()
            getPreferences(MODE_PRIVATE).edit().putBoolean(INTRO_TERMINEE, true).apply()
            afficherConnexion()
        }

        vue.passer.setOnClickListener { terminer() }
        vue.precedent.setOnClickListener { afficher(etape - 1) }
        vue.suivant.setOnClickListener {
            if (etape < pages.lastIndex) afficher(etape + 1) else terminer()
        }
        afficher(depart.coerceIn(pages.indices))
    }

    private data class Page(val titre: Int, val texte: Int, val icone: Int)

    private companion object {
        const val ETAPE = "etape"
        const val INTRO_TERMINEE = "intro_terminee"
        val pages = listOf(
            Page(R.string.intro_titre_sos, R.string.intro_texte_sos, R.drawable.bell_24),
            Page(R.string.intro_titre_suivi, R.string.intro_texte_suivi, R.drawable.map_marker_24),
            Page(R.string.intro_titre_ville, R.string.intro_texte_ville, R.drawable.ic_search_24)
        )
    }

    private fun afficherConnexion() {
        binding = ActivityLoginBinding.inflate(layoutInflater)
        setContentView(binding.root)
        val apiService = ApiClient.retrofit.create(
            com.lushi.citoyenne.data.network.ApiService::class.java
        )
        repository = AuthRepository(apiService, tokenManager)

        binding.btnLogin.setOnClickListener {
            val email    = binding.etEmail.text.toString().trim()
            val password = binding.etPassword.text.toString().trim()

            if (email.isEmpty() || password.isEmpty()) {
                showError(getString(R.string.error_fields))
                return@setOnClickListener
            }

            hideError()
            showLoading(true)

            lifecycleScope.launch {
                when (val result = repository.login(email, password)) {
                    is AuthResult.Success -> goToMain()
                    is AuthResult.Error   -> {
                        showLoading(false)
                        showError(result.message)
                    }
                }
            }
        }

        binding.tvRegisterLink.setOnClickListener {
            startActivity(Intent(this, RegisterActivity::class.java))
        }
    }

    private fun showLoading(loading: Boolean) {
        binding.progressLogin.visibility = if (loading) View.VISIBLE else View.GONE
        binding.btnLogin.isEnabled = !loading
    }

    private fun showError(message: String) {
        binding.tvError.text = message
        binding.tvError.visibility = View.VISIBLE
    }

    private fun hideError() {
        binding.tvError.visibility = View.GONE
    }

    private fun goToMain() {
        startActivity(Intent(this, MainActivity::class.java))
        finish()
    }
}