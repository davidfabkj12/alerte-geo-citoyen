package com.lushi.citoyenne.ui.carte

import android.Manifest
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationManager
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.annotation.StringRes
import androidx.core.content.ContextCompat
import androidx.core.location.LocationManagerCompat
import androidx.fragment.app.Fragment
import com.google.android.gms.location.FusedLocationProviderClient
import com.google.android.gms.location.LocationCallback
import com.google.android.gms.location.LocationRequest
import com.google.android.gms.location.LocationResult
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import com.lushi.citoyenne.R
import com.lushi.citoyenne.data.model.ProcheAlerteNotif
import com.lushi.citoyenne.data.network.MqttManager
import com.lushi.citoyenne.databinding.FragmentCarteBinding
import com.lushi.citoyenne.util.appeler
import org.osmdroid.config.Configuration
import org.osmdroid.tileprovider.tilesource.TileSourceFactory
import org.osmdroid.util.BoundingBox
import org.osmdroid.util.GeoPoint
import org.osmdroid.views.overlay.Marker

class CarteFragment : Fragment() {

    private companion object {
        val PRIS_EN_CHARGE = setOf("en_cours", "en_route", "sur_place")
    }

    private var _binding: FragmentCarteBinding? = null
    private val binding get() = _binding!!

    private lateinit var fusedLocationClient: FusedLocationProviderClient
    private var locationCallback: LocationCallback? = null
    private var markerCitoyen: Marker? = null
    private var markerAlerte: Marker? = null
    private var markerSecouriste: Marker? = null
    private var markerProcheAlerte: Marker? = null
    private var positionActuelle: GeoPoint? = null
    private var positionSecouriste: GeoPoint? = null
    private var positionProcheAlerte: GeoPoint? = null
    private var telSecouriste: String? = null
    // Cadrage automatique sur les deux marqueurs : une seule fois à l'apparition du secouriste.
    private var cadreSurSecouriste = false

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = FragmentCarteBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        configurerOsmdroid()
        configurerCarte()
        setupListeners()
        setupObservers()

        fusedLocationClient = LocationServices.getFusedLocationProviderClient(requireActivity())
    }

    private fun setupObservers() {
        // Position temps réel du secouriste assigné (poussée via MQTT dès la prise en charge).
        MqttManager.positionSecouriste.observe(viewLifecycleOwner) { pos ->
            if (pos == null) retirerMarkerSecouriste()
            else afficherMarkerSecouriste(pos.latitude, pos.longitude)
        }

        // Alerte déclenchée par un proche : marqueur + bannière sur la carte.
        MqttManager.procheAlerte.observe(viewLifecycleOwner) { pa ->
            if (pa?.latitude != null && pa.longitude != null) afficherProcheAlerte(pa)
            else masquerProcheAlerte()
        }

        // Identité + statut du secouriste, pour la bannière d'info.
        MqttManager.notification.observe(viewLifecycleOwner) { notif ->
            val sec = notif?.secouriste
            if (notif != null && sec != null && notif.statut in PRIS_EN_CHARGE) {
                val nom = listOfNotNull(sec.prenom, sec.nom).joinToString(" ").ifBlank { "Secouriste" }
                telSecouriste = sec.telephone
                binding.cardSecouriste.visibility = View.VISIBLE
                binding.tvSecouristeNom.text = nom
                binding.btnAppelerSecouriste.visibility =
                    if (sec.telephone.isNullOrBlank()) View.GONE else View.VISIBLE
                val statutLibelle = when (notif.statut) {
                    "en_cours"  -> getString(R.string.secouriste_pris_en_charge)
                    "en_route"  -> getString(R.string.secouriste_en_route)
                    "sur_place" -> getString(R.string.secouriste_sur_place)
                    else        -> ""
                }
                // Préfixe le statut par la maison mère du secouriste si connue.
                binding.tvSecouristeStatut.text = sec.organisation
                    ?.takeIf { it.isNotBlank() }
                    ?.let { "$it - $statutLibelle" }
                    ?: statutLibelle
            } else if (notif != null && (notif.statut == "cloture" || notif.statut == "annulee")) {
                telSecouriste = null
                binding.cardSecouriste.visibility = View.GONE
            }
        }
    }

    private fun configurerOsmdroid() {
        Configuration.getInstance().apply {
            userAgentValue = requireContext().packageName
            osmdroidBasePath = requireContext().filesDir
            osmdroidTileCache = requireContext().cacheDir
        }
    }

    private fun configurerCarte() {
        binding.mapView.apply {
            setTileSource(TileSourceFactory.MAPNIK)
            setMultiTouchControls(true)
            controller.setZoom(15.0)

            // Position par défaut — Lubumbashi
            controller.setCenter(GeoPoint(-11.6609, 27.4794))
        }
    }

    private fun setupListeners() {
        binding.fabRecenter.setOnClickListener {
            positionActuelle?.let {
                binding.mapView.controller.animateTo(it)
                binding.mapView.controller.setZoom(17.0)
            }
        }

        binding.btnAppelerSecouriste.setOnClickListener {
            requireContext().appeler(telSecouriste)
        }

        // Bannière alerte d'un proche : clic = recentrer dessus, fermer = masquer.
        binding.cardProcheAlerte.setOnClickListener {
            positionProcheAlerte?.let {
                binding.mapView.controller.animateTo(it)
                binding.mapView.controller.setZoom(17.0)
            }
        }
        binding.btnFermerProcheAlerte.setOnClickListener { MqttManager.effacerProcheAlerte() }
    }

    /** Affiche le marqueur et la bannière de l'alerte d'un proche, et cadre dessus. */
    private fun afficherProcheAlerte(pa: ProcheAlerteNotif) {
        val lat = pa.latitude ?: return
        val lng = pa.longitude ?: return
        val point = GeoPoint(lat, lng)
        positionProcheAlerte = point

        val nom = listOfNotNull(pa.prenom, pa.nom).joinToString(" ")
            .ifBlank { getString(R.string.proche_alerte_defaut) }
        binding.cardProcheAlerte.visibility = View.VISIBLE
        binding.tvProcheAlerteNom.text = getString(R.string.proche_alerte_titre, nom)
        binding.tvProcheAlerteType.text =
            getString(R.string.proche_alerte_carte_type, libelleType(pa.type))

        if (markerProcheAlerte == null) {
            markerProcheAlerte = Marker(binding.mapView).apply {
                icon = ContextCompat.getDrawable(requireContext(), R.drawable.ic_marker_alerte)
                setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_CENTER)
            }
            binding.mapView.overlays.add(markerProcheAlerte)
        }
        markerProcheAlerte?.apply { position = point; title = nom }
        binding.mapView.invalidate()
        binding.mapView.controller.animateTo(point)
        binding.mapView.controller.setZoom(16.0)
    }

    private fun masquerProcheAlerte() {
        binding.cardProcheAlerte.visibility = View.GONE
        markerProcheAlerte?.let { binding.mapView.overlays.remove(it) }
        markerProcheAlerte = null
        positionProcheAlerte = null
        binding.mapView.invalidate()
    }

    private fun libelleType(type: String?): String = getString(
        when (type) {
            "medical"  -> R.string.incident_medical
            "securite" -> R.string.incident_securite
            "incendie" -> R.string.incident_incendie
            "accident" -> R.string.incident_accident
            else       -> R.string.incident_autre
        }
    )

    /** L'encadré ne sert qu'à dire pourquoi la position manque : une fois située, la carte suffit. */
    private fun signalerPositionAbsente(@StringRes message: Int, recherche: Boolean) {
        binding.cardPosition.visibility = View.VISIBLE
        binding.tvEtatPosition.setText(message)
        binding.progressCarteGps.visibility = if (recherche) View.VISIBLE else View.GONE
    }

    private fun permis(permission: String) =
        ContextCompat.checkSelfPermission(requireContext(), permission) == PackageManager.PERMISSION_GRANTED

    private fun demarrerLocalisation() {
        // Une position approximative suffit pour se repérer sur la carte.
        if (!permis(Manifest.permission.ACCESS_FINE_LOCATION) && !permis(Manifest.permission.ACCESS_COARSE_LOCATION)) {
            signalerPositionAbsente(R.string.carte_autoriser_position, recherche = false)
            return
        }
        if (positionActuelle == null) {
            val gestionnaire = requireContext().getSystemService(LocationManager::class.java)
            if (gestionnaire != null && LocationManagerCompat.isLocationEnabled(gestionnaire)) {
                signalerPositionAbsente(R.string.localisation_en_cours, recherche = true)
            } else {
                signalerPositionAbsente(R.string.error_gps, recherche = false)
            }
        }
        if (locationCallback != null) return // déjà abonné : la position arrivera d'elle-même

        val locationRequest = LocationRequest.Builder(
            Priority.PRIORITY_HIGH_ACCURACY, 5000L
        ).setMinUpdateIntervalMillis(3000L).build()

        locationCallback = object : LocationCallback() {
            override fun onLocationResult(result: LocationResult) {
                val location: Location = result.lastLocation ?: return
                mettreAJourPosition(location.latitude, location.longitude)
            }
        }

        try {
            fusedLocationClient.requestLocationUpdates(
                locationRequest,
                locationCallback!!,
                requireActivity().mainLooper
            )
        } catch (e: SecurityException) {
            locationCallback = null
            signalerPositionAbsente(R.string.error_gps, recherche = false)
        }
    }

    private fun mettreAJourPosition(latitude: Double, longitude: Double) {
        val geoPoint = GeoPoint(latitude, longitude)
        positionActuelle = geoPoint

        binding.cardPosition.visibility = View.GONE

        // Créer ou déplacer le marqueur citoyen
        if (markerCitoyen == null) {
            markerCitoyen = Marker(binding.mapView).apply {
                title = "Votre position"
                icon = ContextCompat.getDrawable(
                    requireContext(),
                    R.drawable.ic_marker_citoyen
                )
                setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_CENTER)
            }
            binding.mapView.overlays.add(markerCitoyen)
            binding.mapView.controller.animateTo(geoPoint)
            binding.mapView.controller.setZoom(16.0)
        }

        markerCitoyen?.position = geoPoint
        binding.mapView.invalidate()
    }

    /** Crée ou déplace le marqueur du secouriste suivi, puis cadre la vue une fois. */
    private fun afficherMarkerSecouriste(latitude: Double, longitude: Double) {
        val geoPoint = GeoPoint(latitude, longitude)
        positionSecouriste = geoPoint

        if (markerSecouriste == null) {
            markerSecouriste = Marker(binding.mapView).apply {
                title = getString(R.string.secouriste)
                icon = ContextCompat.getDrawable(requireContext(), R.drawable.ic_marker_secouriste)
                setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_CENTER)
            }
            binding.mapView.overlays.add(markerSecouriste)
        }
        markerSecouriste?.position = geoPoint
        binding.mapView.invalidate()

        // Premier affichage : cadrer pour montrer citoyen + secouriste ensemble.
        if (!cadreSurSecouriste) {
            cadreSurSecouriste = true
            cadrerSurLesDeux()
        }
    }

    private fun retirerMarkerSecouriste() {
        markerSecouriste?.let { binding.mapView.overlays.remove(it) }
        markerSecouriste = null
        positionSecouriste = null
        cadreSurSecouriste = false
        binding.mapView.invalidate()
    }

    /** Ajuste le zoom pour afficher à la fois le citoyen et le secouriste. */
    private fun cadrerSurLesDeux() {
        val moi = positionActuelle
        val sec = positionSecouriste ?: return
        if (moi == null) {
            binding.mapView.controller.animateTo(sec)
            return
        }
        val box = BoundingBox.fromGeoPoints(listOf(moi, sec)).increaseByScale(1.6f)
        binding.mapView.post { binding.mapView.zoomToBoundingBox(box, true, 80) }
    }

    fun afficherMarkerAlerte(latitude: Double, longitude: Double, titre: String) {
        if (markerAlerte == null) {
            markerAlerte = Marker(binding.mapView).apply {
                icon = ContextCompat.getDrawable(
                    requireContext(),
                    R.drawable.ic_marker_alerte
                )
                setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_CENTER)
            }
            binding.mapView.overlays.add(markerAlerte)
        }

        markerAlerte?.apply {
            position = GeoPoint(latitude, longitude)
            title = titre
        }
        binding.mapView.invalidate()
    }

    override fun onResume() {
        super.onResume()
        binding.mapView.onResume()
        demarrerLocalisation() // aussi au retour des réglages, où l'accès a pu être accordé
    }

    override fun onPause() {
        super.onPause()
        binding.mapView.onPause()
    }

    override fun onDestroyView() {
        super.onDestroyView()
        locationCallback?.let { fusedLocationClient.removeLocationUpdates(it) }
        locationCallback = null
        _binding = null
    }
}