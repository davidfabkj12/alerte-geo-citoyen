package com.lushi.citoyenne.ui.profil

import android.content.Intent
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.fragment.app.Fragment
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.LinearLayoutManager
import com.lushi.citoyenne.LoginActivity
import com.lushi.citoyenne.R
import com.lushi.citoyenne.data.local.TokenManager
import com.lushi.citoyenne.ui.disparitions.NotificationsDisparitions
import com.lushi.citoyenne.data.network.ApiClient
import com.lushi.citoyenne.data.network.ApiService
import com.lushi.citoyenne.data.network.MqttManager
import com.lushi.citoyenne.data.repository.AlerteRepository
import com.lushi.citoyenne.data.repository.AuthResult
import com.lushi.citoyenne.databinding.FragmentProfilBinding
import kotlinx.coroutines.launch

class ProfilFragment : Fragment() {

    private var _binding: FragmentProfilBinding? = null
    private val binding get() = _binding!!

    private lateinit var tokenManager: TokenManager
    private lateinit var repository: AlerteRepository
    private val adapter = AlerteHistoriqueAdapter()

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = FragmentProfilBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        tokenManager = TokenManager(requireContext())
        val apiService = ApiClient.retrofit.create(ApiService::class.java)
        repository = AlerteRepository(apiService, tokenManager)

        afficherIdentite()
        configurerListe()
        com.lushi.citoyenne.ui.disparitions.choixVille(this, binding.btnVille)
        binding.btnDeconnexion.setOnClickListener { deconnecter() }
        binding.btnReessayerAlertes.setOnClickListener { chargerHistorique() }

        chargerHistorique()
    }

    private fun afficherIdentite() {
        val nom = tokenManager.getUserName().ifBlank { "-" }
        binding.tvNom.text = nom
        binding.tvInitiales.text = initiales(nom)
        binding.tvEmail.text = tokenManager.getEmail().ifBlank { "-" }
        binding.tvTelephone.text = tokenManager.getTelephone().ifBlank { "-" }
        binding.tvRole.text = when (tokenManager.getUserRole()) {
            "citoyen" -> getString(R.string.profil_role_citoyen)
            else      -> tokenManager.getUserRole() ?: getString(R.string.profil_role_citoyen)
        }
    }

    /** Initiales (1 à 2 lettres) tirées du nom complet, pour l'avatar. */
    private fun initiales(nomComplet: String): String {
        val mots = nomComplet.trim().split(Regex("\\s+")).filter { it.isNotBlank() }
        return when {
            mots.isEmpty() -> "?"
            mots.size == 1 -> mots[0].take(1).uppercase()
            else -> (mots.first().take(1) + mots.last().take(1)).uppercase()
        }
    }

    private fun configurerListe() {
        binding.rvAlertes.layoutManager = LinearLayoutManager(requireContext())
        binding.rvAlertes.adapter = adapter
    }

    private fun chargerHistorique() {
        binding.progressAlertes.visibility = View.VISIBLE
        binding.tvAucuneAlerte.visibility = View.GONE
        binding.layoutErreurAlertes.visibility = View.GONE

        lifecycleScope.launch {
            val result = repository.mesAlertes()
            // Le fragment peut avoir été détruit pendant l'appel réseau.
            if (_binding == null) return@launch

            binding.progressAlertes.visibility = View.GONE
            when (result) {
                is AuthResult.Success -> {
                    binding.rvAlertes.visibility = View.VISIBLE
                    adapter.submitList(result.data)
                    binding.tvAucuneAlerte.visibility =
                        if (result.data.isEmpty()) View.VISIBLE else View.GONE
                }
                is AuthResult.Error -> {
                    // Échec de chargement : panneau Réessayer plutôt qu'un faux « aucune alerte ».
                    binding.rvAlertes.visibility = View.GONE
                    binding.tvAucuneAlerte.visibility = View.GONE
                    binding.layoutErreurAlertes.visibility = View.VISIBLE
                    binding.tvErreurAlertes.text = result.message
                }
            }
        }
    }

    private fun deconnecter() {
        MqttManager.deconnecter()
        tokenManager.clear()
        NotificationsDisparitions.synchroniser(requireContext(), effacer = true)
        val intent = Intent(requireContext(), LoginActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)
        startActivity(intent)
        requireActivity().finish()
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }
}
