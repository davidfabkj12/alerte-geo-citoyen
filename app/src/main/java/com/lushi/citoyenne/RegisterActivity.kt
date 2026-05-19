package com.lushi.citoyenne

import android.content.Intent
import android.os.Bundle
import android.view.View
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.lifecycleScope
import com.lushi.citoyenne.data.local.TokenManager
import com.lushi.citoyenne.data.network.ApiClient
import com.lushi.citoyenne.data.network.ApiService
import com.lushi.citoyenne.data.repository.AuthRepository
import com.lushi.citoyenne.data.repository.AuthResult
import com.lushi.citoyenne.databinding.ActivityRegisterBinding
import kotlinx.coroutines.launch

class RegisterActivity : AppCompatActivity() {

    private lateinit var binding: ActivityRegisterBinding
    private lateinit var repository: AuthRepository

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityRegisterBinding.inflate(layoutInflater)
        setContentView(binding.root)

        val tokenManager = TokenManager(this)
        val apiService   = ApiClient.retrofit.create(ApiService::class.java)
        repository       = AuthRepository(apiService, tokenManager)

        binding.btnBack.setOnClickListener { finish() }

        binding.btnRegister.setOnClickListener {
            val nom       = binding.etNom.text.toString().trim()
            val prenom    = binding.etPrenom.text.toString().trim()
            val telephone = binding.etTelephone.text.toString().trim()
            val email     = binding.etEmail.text.toString().trim()
            val password  = binding.etPassword.text.toString().trim()

            if (nom.isEmpty() || prenom.isEmpty() || telephone.isEmpty()
                || email.isEmpty() || password.isEmpty()) {
                showError(getString(R.string.error_fields))
                return@setOnClickListener
            }

            if (password.length < 8) {
                showError("Le mot de passe doit contenir au moins 8 caractères")
                return@setOnClickListener
            }

            hideError()
            showLoading(true)

            lifecycleScope.launch {
                when (val result = repository.register(nom, prenom, telephone, email, password)) {
                    is AuthResult.Success -> {
                        startActivity(Intent(this@RegisterActivity, MainActivity::class.java))
                        finish()
                    }
                    is AuthResult.Error -> {
                        showLoading(false)
                        showError(result.message)
                    }
                }
            }
        }

        binding.tvLoginLink.setOnClickListener { finish() }
    }

    private fun showLoading(loading: Boolean) {
        binding.progressRegister.visibility = if (loading) View.VISIBLE else View.GONE
        binding.btnRegister.isEnabled = !loading
    }

    private fun showError(message: String) {
        binding.tvError.text = message
        binding.tvError.visibility = View.VISIBLE
    }

    private fun hideError() {
        binding.tvError.visibility = View.GONE
    }
}