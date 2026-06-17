package com.lushi.citoyenne.ui.proches

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.Toast
import androidx.core.widget.doAfterTextChanged
import androidx.fragment.app.Fragment
import androidx.fragment.app.viewModels
import androidx.navigation.fragment.findNavController
import androidx.recyclerview.widget.LinearLayoutManager
import com.lushi.citoyenne.R
import com.lushi.citoyenne.data.local.TokenManager
import com.lushi.citoyenne.data.network.ApiClient
import com.lushi.citoyenne.data.network.ApiService
import com.lushi.citoyenne.data.repository.ProcheRepository
import com.lushi.citoyenne.databinding.FragmentRechercheProcheBinding

/** Page plein écran : rechercher un citoyen et l'inviter dans son réseau de proches. */
class RechercheProcheFragment : Fragment() {

    private var _binding: FragmentRechercheProcheBinding? = null
    private val binding get() = _binding!!

    private val viewModel: RechercheProcheViewModel by viewModels {
        val apiService = ApiClient.retrofit.create(ApiService::class.java)
        val repository = ProcheRepository(apiService, TokenManager(requireContext()))
        RechercheProcheViewModelFactory(repository)
    }

    private val adapter by lazy { RechercheProcheAdapter(onInviter = viewModel::inviter) }

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = FragmentRechercheProcheBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        binding.toolbar.setNavigationOnClickListener { findNavController().navigateUp() }

        binding.rvResultats.layoutManager = LinearLayoutManager(requireContext())
        binding.rvResultats.adapter = adapter

        binding.etRecherche.doAfterTextChanged {
            viewModel.rechercher(it?.toString().orEmpty())
            majEtatVide()
        }

        observer()
        binding.etRecherche.requestFocus()
        majEtatVide()
    }

    private fun observer() {
        viewModel.resultats.observe(viewLifecycleOwner) {
            adapter.submitList(it)
            majEtatVide()
        }

        viewModel.invites.observe(viewLifecycleOwner) { adapter.majInvites(it) }

        viewModel.chargement.observe(viewLifecycleOwner) { enCours ->
            binding.progressRecherche.visibility = if (enCours) View.VISIBLE else View.GONE
            majEtatVide()
        }

        viewModel.erreur.observe(viewLifecycleOwner) { majEtatVide() }

        viewModel.message.observe(viewLifecycleOwner) { message ->
            if (message != null) {
                Toast.makeText(requireContext(), message, Toast.LENGTH_SHORT).show()
                viewModel.messageConsomme()
            }
        }
    }

    /**
     * Choisit le message d'état central : invite (terme trop court), aucun résultat,
     * ou erreur. Masqué dès qu'il y a des résultats ou pendant le chargement.
     */
    private fun majEtatVide() {
        val terme = binding.etRecherche.text?.toString()?.trim().orEmpty()
        val enCours = viewModel.chargement.value == true
        val resultats = viewModel.resultats.value ?: emptyList()
        val erreur = viewModel.erreur.value

        val texte: String? = when {
            enCours -> null
            erreur != null -> erreur
            terme.length < 2 -> getString(R.string.recherche_invite)
            resultats.isEmpty() -> getString(R.string.recherche_aucun_resultat, terme)
            else -> null
        }
        binding.tvEtatVide.text = texte ?: ""
        binding.tvEtatVide.visibility = if (texte != null) View.VISIBLE else View.GONE
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }
}
