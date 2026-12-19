package com.lushi.citoyenne.ui.proches

import android.content.ActivityNotFoundException
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.Toast
import androidx.fragment.app.Fragment
import androidx.fragment.app.viewModels
import androidx.navigation.fragment.findNavController
import androidx.recyclerview.widget.LinearLayoutManager
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.lushi.citoyenne.R
import com.lushi.citoyenne.data.local.TokenManager
import com.lushi.citoyenne.data.model.Proche
import com.lushi.citoyenne.data.network.ApiClient
import com.lushi.citoyenne.data.network.ApiService
import com.lushi.citoyenne.data.repository.ProcheRepository
import com.lushi.citoyenne.databinding.FragmentProchesBinding
import com.lushi.citoyenne.util.BlocageNotifications
import com.lushi.citoyenne.util.blocageNotifications
import com.lushi.citoyenne.util.intentDetailsApplication
import com.lushi.citoyenne.util.intentReglagesNotifications

class ProchesFragment : Fragment() {

    private var _binding: FragmentProchesBinding? = null
    private val binding get() = _binding!!

    private val viewModel: ProchesViewModel by viewModels {
        val apiService = ApiClient.retrofit.create(ApiService::class.java)
        val repository = ProcheRepository(apiService, TokenManager(requireContext()))
        ProchesViewModelFactory(repository)
    }

    private val procheAdapter by lazy { ProcheAdapter(onRetirer = ::confirmerRetrait) }
    private val invitationAdapter by lazy {
        InvitationAdapter(onReponse = { invitation, reponse ->
            viewModel.repondre(invitation.id, reponse)
        })
    }

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = FragmentProchesBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        binding.rvProches.layoutManager = LinearLayoutManager(requireContext())
        binding.rvProches.adapter = procheAdapter
        binding.rvInvitations.layoutManager = LinearLayoutManager(requireContext())
        binding.rvInvitations.adapter = invitationAdapter

        binding.fabAjouter.setOnClickListener {
            findNavController().navigate(R.id.action_proches_to_recherche)
        }
        binding.btnReessayerProches.setOnClickListener { viewModel.charger() }

        observer()
        viewModel.charger()
    }

    private fun observer() {
        viewModel.proches.observe(viewLifecycleOwner) { proches ->
            procheAdapter.submitList(proches)
            // Pas d'état « aucun proche » si on est en réalité en erreur de chargement.
            val enErreur = viewModel.erreurChargement.value != null
            binding.tvAucunProche.visibility =
                if (proches.isEmpty() && !enErreur) View.VISIBLE else View.GONE
        }
        viewModel.erreurChargement.observe(viewLifecycleOwner) { erreur ->
            val enErreur = erreur != null
            binding.layoutErreurProches.visibility = if (enErreur) View.VISIBLE else View.GONE
            binding.tvErreurProches.text = erreur ?: ""
            binding.rvProches.visibility = if (enErreur) View.GONE else View.VISIBLE
            if (enErreur) binding.tvAucunProche.visibility = View.GONE
        }
        viewModel.invitations.observe(viewLifecycleOwner) { invitations ->
            invitationAdapter.submitList(invitations)
            binding.sectionInvitations.visibility =
                if (invitations.isEmpty()) View.GONE else View.VISIBLE
        }
        viewModel.chargement.observe(viewLifecycleOwner) { enCours ->
            binding.progressProches.visibility = if (enCours) View.VISIBLE else View.GONE
        }
        viewModel.message.observe(viewLifecycleOwner) { message ->
            if (message != null) {
                Toast.makeText(requireContext(), message, Toast.LENGTH_SHORT).show()
                viewModel.messageConsomme()
            }
        }
    }

    override fun onResume() {
        super.onResume()
        majAvertissementNotifications() // aussi au retour des réglages
    }

    /** Sans notifications, l'alerte d'un proche passerait inaperçue hors de l'application. */
    private fun majAvertissementNotifications() {
        val blocage = requireContext().blocageNotifications()
        binding.cardNotifications.visibility =
            if (blocage == BlocageNotifications.AUCUN) View.GONE else View.VISIBLE
        binding.btnActiverNotifications.setOnClickListener {
            val contexte = requireContext()
            try {
                startActivity(contexte.intentReglagesNotifications(blocage))
            } catch (_: ActivityNotFoundException) {
                startActivity(contexte.intentDetailsApplication())
            }
        }
    }

    private fun confirmerRetrait(proche: Proche) {
        val nom = "${proche.prenom} ${proche.nom}".trim()
        MaterialAlertDialogBuilder(requireContext())
            .setTitle(R.string.proches_retirer_titre)
            .setMessage(getString(R.string.proches_retirer_confirmation, nom))
            .setNegativeButton(R.string.annuler, null)
            .setPositiveButton(R.string.proches_retirer) { _, _ -> viewModel.retirer(proche.id) }
            .show()
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }
}