package com.lushi.citoyenne.ui.alerte

import android.Manifest
import android.content.pm.PackageManager
import android.location.Location
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import androidx.fragment.app.Fragment
import androidx.fragment.app.viewModels
import com.google.android.gms.location.FusedLocationProviderClient
import com.google.android.gms.location.LocationCallback
import com.google.android.gms.location.LocationRequest
import com.google.android.gms.location.LocationResult
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import com.lushi.citoyenne.data.local.TokenManager
import com.lushi.citoyenne.data.network.ApiClient
import com.lushi.citoyenne.data.network.ApiService
import com.lushi.citoyenne.data.model.NotificationCitoyen
import com.lushi.citoyenne.data.network.MqttManager
import com.lushi.citoyenne.data.repository.AlerteRepository
import com.lushi.citoyenne.databinding.FragmentAlerteBinding
import com.lushi.citoyenne.ui.common.StatutAlerteUi
import com.lushi.citoyenne.util.appeler
import com.lushi.citoyenne.R

class AlerteFragment : Fragment() {

    private var _binding: FragmentAlerteBinding? = null
    private val binding get() = _binding!!

    private lateinit var fusedLocationClient: FusedLocationProviderClient
    private var locationCallback: LocationCallback? = null
    private var telSecouriste: String? = null

    private val viewModel: AlerteViewModel by viewModels {
        val tokenManager = TokenManager(requireContext())
        val apiService   = ApiClient.retrofit.create(ApiService::class.java)
        AlerteViewModelFactory(AlerteRepository(apiService, tokenManager))
    }

    private val requestPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { permissions ->
        if (permissions[Manifest.permission.ACCESS_FINE_LOCATION] == true) {
            startLocationUpdates()
        } else {
            viewModel.setGpsUnavailable()
        }
    }

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = FragmentAlerteBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        fusedLocationClient = LocationServices.getFusedLocationProviderClient(requireActivity())

        setupObservers()
        setupListeners()
        requestLocationPermission()

        // Sélection par défaut — médical
        binding.toggleType.check(R.id.btn_medical)

        // Réafficher une éventuelle alerte encore active (app relancée / onglet recréé).
        viewModel.restaurerAlerteActive()
    }

    private fun setupObservers() {
        // État de la connexion temps réel (indicateur d'en-tête).
        MqttManager.connecte.observe(viewLifecycleOwner) { connecte ->
            val couleur = if (connecte) R.color.mqtt_connected else R.color.mqtt_disconnected
            val libelle = if (connecte) R.string.mqtt_connected else R.string.mqtt_disconnected
            binding.mqttIndicator.backgroundTintList =
                ContextCompat.getColorStateList(requireContext(), couleur)
            binding.tvMqttStatus.text = getString(libelle)
        }

        // Mise à jour de statut reçue en temps réel via MQTT.
        MqttManager.notification.observe(viewLifecycleOwner) { notif ->
            if (notif != null) {
                afficherStatutTempsReel(notif.statut)
                // Mémoriser le numéro du secouriste pour le bouton « Appeler ».
                notif.secouriste?.telephone?.let { telSecouriste = it }
                majBoutonAppel(notif.statut)
                // Mentionner la maison mère du secouriste, si connue.
                afficherOrganisation(notif.statut, notif.secouriste?.organisation)
            }
        }

        viewModel.gpsState.observe(viewLifecycleOwner) { state ->
            when (state) {
                is GpsState.Searching -> {
                    binding.tvGpsStatus.text = getString(R.string.label_gps_searching)
                    binding.progressGps.visibility = View.VISIBLE
                    binding.btnSos.isEnabled = false
                    binding.btnSos.alpha = 0.5f
                }
                is GpsState.Ready -> {
                    binding.tvGpsStatus.text = getString(R.string.label_gps_ready) +
                            " (${String.format("%.4f", state.latitude)}, " +
                            "${String.format("%.4f", state.longitude)})"
                    binding.progressGps.visibility = View.GONE
                    binding.btnSos.isEnabled = true
                    binding.btnSos.alpha = 1.0f
                }
                is GpsState.Unavailable -> {
                    binding.tvGpsStatus.text = getString(R.string.error_gps)
                    binding.progressGps.visibility = View.GONE
                    binding.btnSos.isEnabled = false
                    binding.btnSos.alpha = 0.5f
                }
            }
        }

        viewModel.uiState.observe(viewLifecycleOwner) { state ->
            when (state) {
                is AlerteUiState.Idle -> {
                    binding.btnSos.isEnabled = true
                    binding.cardStatut.visibility = View.GONE
                    binding.btnAppelerSecouriste.visibility = View.GONE
                    telSecouriste = null
                }
                is AlerteUiState.Loading -> {
                    binding.btnSos.isEnabled = false
                    binding.btnSos.alpha = 0.7f
                }
                is AlerteUiState.Success -> {
                    binding.btnSos.alpha = 1.0f
                    binding.cardStatut.visibility = View.VISIBLE
                    // Alerte tout juste créée : en_attente → annulation encore possible.
                    binding.btnAnnuler.isEnabled = true
                    binding.btnAnnuler.visibility = View.VISIBLE
                    binding.tvAnnulerInfo.visibility = View.GONE
                    binding.btnAppelerSecouriste.visibility = View.GONE
                    binding.tvAlerteStatut.text = "Alerte envoyée — en attente de prise en charge"
                }
                is AlerteUiState.Active -> {
                    // Alerte active retrouvée au lancement : réafficher selon son statut réel.
                    binding.btnSos.isEnabled = true
                    binding.btnSos.alpha = 1.0f
                    binding.btnAnnuler.isEnabled = true
                    afficherStatutTempsReel(state.alerte.statut)
                    afficherOrganisation(state.alerte.statut, state.alerte.secouriste?.organisation)
                    // Si déjà prise en charge : reprendre le suivi du secouriste (carte +
                    // bouton appel) via MQTT, à partir des infos renvoyées par mes-alertes.
                    val sec = state.alerte.secouriste
                    if (sec != null && state.alerte.statut in setOf("en_cours", "en_route", "sur_place")) {
                        MqttManager.restaurerSuivi(
                            NotificationCitoyen(
                                alerte_id = state.alerte.id,
                                statut = state.alerte.statut,
                                timestamp = null,
                                secouriste = sec
                            )
                        )
                    }
                }
                is AlerteUiState.Annulation -> {
                    binding.cardStatut.visibility = View.VISIBLE
                    binding.btnAnnuler.isEnabled = false
                    binding.tvAlerteStatut.text = "Annulation en cours…"
                }
                is AlerteUiState.Annulee -> {
                    binding.cardStatut.visibility = View.GONE
                    binding.btnAnnuler.isEnabled = true
                    binding.btnSos.isEnabled = true
                    binding.btnSos.alpha = 1.0f
                    Toast.makeText(requireContext(), "Alerte annulée", Toast.LENGTH_SHORT).show()
                    viewModel.reset()
                }
                is AlerteUiState.Error -> {
                    binding.btnSos.isEnabled = true
                    binding.btnSos.alpha = 1.0f
                    binding.btnAnnuler.isEnabled = true
                    binding.tvAlerteStatut.text = state.message
                    binding.cardStatut.visibility = View.VISIBLE
                }
            }
        }
    }

    /** Affiche le statut courant de l'alerte (poussé en temps réel par le backend). */
    private fun afficherStatutTempsReel(statut: String) {
        binding.cardStatut.visibility = View.VISIBLE
        val libelle = getString(StatutAlerteUi.libelle(statut))
        binding.tvAlerteStatut.text = when (statut) {
            "en_attente" -> "Alerte envoyée — en attente de prise en charge"
            "en_cours"  -> "Un secouriste a pris en charge votre alerte"
            "en_route"  -> "Le secouriste est en route"
            "sur_place" -> "Le secouriste est sur place"
            "cloture"   -> "Alerte clôturée — intervention terminée"
            "annulee"   -> "Alerte annulée"
            else        -> libelle
        }
        binding.tvAlerteStatut.setTextColor(
            ContextCompat.getColor(requireContext(), StatutAlerteUi.couleur(statut))
        )

        // L'annulation par le citoyen n'est possible que TANT QUE l'alerte n'est pas
        // prise en charge (`en_attente`). Dès qu'un secouriste l'a prise en charge,
        // l'annulation passe par le secouriste (après accord avec le citoyen, ex. appel).
        if (statut == "en_attente") {
            binding.btnAnnuler.visibility = View.VISIBLE
        } else {
            binding.btnAnnuler.visibility = View.GONE
            if (statut == "en_cours" || statut == "en_route" || statut == "sur_place") {
                binding.tvAnnulerInfo.visibility = View.VISIBLE
            } else {
                binding.tvAnnulerInfo.visibility = View.GONE
            }
        }
    }

    private fun setupListeners() {
        binding.toggleType.addOnButtonCheckedListener { _, checkedId, isChecked ->
            if (isChecked) {
                val type = when (checkedId) {
                    R.id.btn_medical  -> "medical"
                    R.id.btn_securite -> "securite"
                    R.id.btn_incendie -> "incendie"
                    R.id.btn_accident -> "accident"
                    else              -> "medical"
                }
                viewModel.setTypeIncident(type)
            }
        }

        binding.btnSos.setOnClickListener {
            val description = binding.etDescription.text?.toString()?.trim()?.ifBlank { null }
            viewModel.envoyerAlerte(description)
        }

        binding.btnAnnuler.setOnClickListener {
            // Annule réellement l'alerte côté backend (sinon elle reste « en attente »).
            viewModel.annuler()
        }

        binding.btnAppelerSecouriste.setOnClickListener {
            requireContext().appeler(telSecouriste)
        }
    }

    /** Affiche le bouton « Appeler » uniquement si l'alerte est prise en charge et qu'on a un numéro. */
    private fun majBoutonAppel(statut: String) {
        val visible = statut in setOf("en_cours", "en_route", "sur_place") && !telSecouriste.isNullOrBlank()
        binding.btnAppelerSecouriste.visibility = if (visible) View.VISIBLE else View.GONE
    }

    /** Mentionne la maison mère du secouriste à la suite du statut, si prise en charge + connue. */
    private fun afficherOrganisation(statut: String, organisation: String?) {
        if (statut in setOf("en_cours", "en_route", "sur_place") && !organisation.isNullOrBlank()) {
            binding.tvAlerteStatut.text = "${binding.tvAlerteStatut.text} — $organisation"
        }
    }

    private fun requestLocationPermission() {
        when {
            ContextCompat.checkSelfPermission(
                requireContext(),
                Manifest.permission.ACCESS_FINE_LOCATION
            ) == PackageManager.PERMISSION_GRANTED -> {
                startLocationUpdates()
            }
            else -> {
                requestPermissionLauncher.launch(
                    arrayOf(
                        Manifest.permission.ACCESS_FINE_LOCATION,
                        Manifest.permission.ACCESS_COARSE_LOCATION
                    )
                )
            }
        }
    }

    private fun startLocationUpdates() {
        val locationRequest = LocationRequest.Builder(
            Priority.PRIORITY_HIGH_ACCURACY, 10000L
        ).setMinUpdateIntervalMillis(5000L).build()

        locationCallback = object : LocationCallback() {
            override fun onLocationResult(result: LocationResult) {
                val location: Location = result.lastLocation ?: return
                viewModel.setGpsPosition(location.latitude, location.longitude)
            }
        }

        try {
            fusedLocationClient.requestLocationUpdates(
                locationRequest,
                locationCallback!!,
                requireActivity().mainLooper
            )
        } catch (e: SecurityException) {
            viewModel.setGpsUnavailable()
        }
    }

    override fun onDestroyView() {
        super.onDestroyView()
        locationCallback?.let { fusedLocationClient.removeLocationUpdates(it) }
        _binding = null
    }
}