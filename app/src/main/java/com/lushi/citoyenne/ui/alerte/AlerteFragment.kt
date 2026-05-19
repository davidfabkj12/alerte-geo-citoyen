package com.lushi.citoyenne.ui.alerte

import android.Manifest
import android.content.pm.PackageManager
import android.location.Location
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import androidx.fragment.app.Fragment
import com.google.android.gms.location.FusedLocationProviderClient
import com.google.android.gms.location.LocationCallback
import com.google.android.gms.location.LocationRequest
import com.google.android.gms.location.LocationResult
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import com.lushi.citoyenne.data.local.TokenManager
import com.lushi.citoyenne.data.network.ApiClient
import com.lushi.citoyenne.data.network.ApiService
import com.lushi.citoyenne.data.repository.AlerteRepository
import com.lushi.citoyenne.databinding.FragmentAlerteBinding
import com.lushi.citoyenne.R

class AlerteFragment : Fragment() {

    private var _binding: FragmentAlerteBinding? = null
    private val binding get() = _binding!!

    private lateinit var fusedLocationClient: FusedLocationProviderClient
    private lateinit var viewModel: AlerteViewModel
    private var locationCallback: LocationCallback? = null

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

        val tokenManager = TokenManager(requireContext())
        val apiService   = ApiClient.retrofit.create(ApiService::class.java)
        val repository   = AlerteRepository(apiService, tokenManager)
        viewModel        = AlerteViewModel(repository)

        fusedLocationClient = LocationServices.getFusedLocationProviderClient(requireActivity())

        setupObservers()
        setupListeners()
        requestLocationPermission()

        // Sélection par défaut — médical
        binding.toggleType.check(R.id.btn_medical)
    }

    private fun setupObservers() {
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
                }
                is AlerteUiState.Loading -> {
                    binding.btnSos.isEnabled = false
                    binding.btnSos.alpha = 0.7f
                }
                is AlerteUiState.Success -> {
                    binding.btnSos.alpha = 1.0f
                    binding.cardStatut.visibility = View.VISIBLE
                    binding.tvAlerteStatut.text = "Alerte envoyée — en attente de prise en charge"
                }
                is AlerteUiState.Error -> {
                    binding.btnSos.isEnabled = true
                    binding.btnSos.alpha = 1.0f
                    binding.tvAlerteStatut.text = state.message
                    binding.cardStatut.visibility = View.VISIBLE
                }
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
            viewModel.envoyerAlerte()
        }

        binding.btnAnnuler.setOnClickListener {
            viewModel.reset()
            binding.cardStatut.visibility = View.GONE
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