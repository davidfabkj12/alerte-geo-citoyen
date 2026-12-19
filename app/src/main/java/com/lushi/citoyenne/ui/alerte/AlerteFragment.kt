package com.lushi.citoyenne.ui.alerte

import android.Manifest
import android.content.ActivityNotFoundException
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Rect
import android.location.Location
import android.net.Uri
import android.os.Bundle
import android.os.SystemClock
import android.view.HapticFeedbackConstants
import android.view.LayoutInflater
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AlertDialog
import androidx.core.content.ContextCompat
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import androidx.core.view.doOnPreDraw
import androidx.fragment.app.Fragment
import androidx.fragment.app.viewModels
import androidx.work.WorkManager
import com.google.android.material.button.MaterialButton
import com.google.android.gms.location.FusedLocationProviderClient
import com.google.android.gms.location.LocationCallback
import com.google.android.gms.location.LocationRequest
import com.google.android.gms.location.LocationResult
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import com.lushi.citoyenne.BuildConfig
import com.lushi.citoyenne.data.local.SosEnAttenteLocal
import com.lushi.citoyenne.data.local.TokenManager
import com.lushi.citoyenne.envoi.PlanificateurSosWorkManager
import com.lushi.citoyenne.data.network.ApiClient
import com.lushi.citoyenne.data.network.ApiService
import com.lushi.citoyenne.data.model.NotificationCitoyen
import com.lushi.citoyenne.data.model.NumeroUrgence
import com.lushi.citoyenne.data.network.MqttManager
import com.lushi.citoyenne.data.repository.AlerteRepository
import com.lushi.citoyenne.databinding.FragmentAlerteBinding
import com.lushi.citoyenne.ui.common.StatutAlerteUi
import com.lushi.citoyenne.util.appeler
import com.lushi.citoyenne.R
import java.util.Locale

class AlerteFragment : Fragment() {

    private var _binding: FragmentAlerteBinding? = null
    private val binding get() = _binding!!

    private lateinit var fusedLocationClient: FusedLocationProviderClient
    private var locationCallback: LocationCallback? = null
    private var telSecouriste: String? = null

    // Maintien prolongé du bouton SOS (anti-déclenchement accidentel). Minuté sur
    // l'horloge et non sur une animation : quand l'utilisateur désactive les animations,
    // un animateur se termine aussitôt et l'envoi partirait au premier contact.
    private var debutMaintienSos = 0L // 0 : aucun maintien en cours
    private var sosComplet = false
    private val suiviMaintienSos = object : Runnable {
        override fun run() {
            val b = _binding ?: return
            if (debutMaintienSos == 0L) return
            val ecoule = SystemClock.uptimeMillis() - debutMaintienSos
            b.progressSos.progress = (ecoule * 100 / DUREE_MAINTIEN_SOS_MS).toInt().coerceAtMost(100)
            if (ecoule >= DUREE_MAINTIEN_SOS_MS) {
                debutMaintienSos = 0L
                sosComplet = true
                declencherEnvoiSos()
            } else {
                b.btnSos.postOnAnimation(this)
            }
        }
    }

    // --- Garde-fou « anti-retour » du statut affiché ---
    // L'écran reçoit le statut de deux sources concurrentes : les notifications MQTT
    // (temps réel) et la restauration via mes-alertes (asynchrone, rejouée à chaque
    // retour sur l'onglet). Sans garde-fou, une réponse mes-alertes arrivée en retard
    // peut écraser un statut plus récent (ex. revenir à « en attente » après clôture).
    // On interdit donc tout statut de rang inférieur au dernier appliqué. Le compteur
    // est remis à zéro à chaque nouvelle alerte (état Success) et au retour à l'état Idle.
    private val rangStatut = mapOf(
        "en_attente" to 0, "en_cours" to 1, "en_route" to 2,
        "sur_place" to 3, "cloture" to 4, "annulee" to 4
    )
    private var statutCourant: String? = null

    /**
     * Applique un statut à l'écran s'il est au moins aussi avancé que le dernier
     * appliqué (jamais de retour en arrière). Ignore les statuts inconnus.
     */
    private fun appliquerStatut(statut: String, telephone: String?, organisation: String?) {
        val rangNouveau = rangStatut[statut] ?: return
        val rangActuel = statutCourant?.let { rangStatut[it] } ?: -1
        if (rangNouveau < rangActuel) return
        statutCourant = statut
        afficherStatutTempsReel(statut)
        telephone?.let { telSecouriste = it }
        majBoutonAppel(statut)
        afficherOrganisation(statut, organisation)
    }

    private val viewModel: AlerteViewModel by viewModels {
        val tokenManager = TokenManager(requireContext())
        val apiService   = ApiClient.retrofit.create(ApiService::class.java)
        AlerteViewModelFactory(
            AlerteRepository(apiService, tokenManager),
            SosEnAttenteLocal(tokenManager),
            PlanificateurSosWorkManager(requireContext())
        )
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

        // Infos techniques (état MQTT, coordonnées GPS brutes) réservées au dev :
        // visibles seulement en build debug, masquées en production.
        if (!BuildConfig.DEBUG) {
            binding.layoutMqttStatus.visibility = View.GONE
        }

        setupObservers()
        setupListeners()
        requestLocationPermission()

        // Sélection par défaut -médical
        binding.toggleType.check(R.id.btn_medical)
    }

    private fun setupObservers() {
        // État de la connexion temps réel (indicateur d'en-tête).
        var premierEtat = true
        MqttManager.connecte.observe(viewLifecycleOwner) { connecte ->
            // La première valeur arrive aussi hors ligne. Restaurer alors le SOS local.
            if (connecte) viewModel.actualiserApresConnexion()
            else if (premierEtat) viewModel.restaurerAlerteActive()
            premierEtat = false
            val couleur = if (connecte) R.color.mqtt_connected else R.color.mqtt_disconnected
            val libelle = if (connecte) R.string.mqtt_connected else R.string.mqtt_disconnected
            binding.mqttIndicator.backgroundTintList =
                ContextCompat.getColorStateList(requireContext(), couleur)
            binding.tvMqttStatus.text = getString(libelle)
        }

        // Mise à jour de statut reçue en temps réel via MQTT. Le garde-fou anti-retour
        // (appliquerStatut) empêche un statut plus ancien d'écraser un plus récent.
        MqttManager.notification.observe(viewLifecycleOwner) { notif ->
            if (notif != null) {
                appliquerStatut(notif.statut, notif.secouriste?.telephone, notif.secouriste?.organisation)
                if (notif.escalade == "aucun_secouriste" && statutCourant == "en_attente") {
                    afficherEscalade(true)
                }
            }
        }

        viewModel.numerosUrgence.observe(viewLifecycleOwner) { afficherNumerosUrgence(it) }

        // Envoi différé du SOS (pas de réseau au moment du SOS) : dès qu'il aboutit
        // ou est refusé, on relit l'état réel de l'alerte.
        WorkManager.getInstance(requireContext())
            .getWorkInfosForUniqueWorkLiveData(PlanificateurSosWorkManager.NOM_TACHE)
            .observe(viewLifecycleOwner) { infos ->
                if (infos.any { it.state.isFinished }) viewModel.surFinEnvoiDiffere()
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
                    // En prod : message simple. En debug : coordonnées brutes pour le dev.
                    binding.tvGpsStatus.text = if (BuildConfig.DEBUG) {
                        getString(R.string.label_gps_ready) +
                                " (${String.format("%.4f", state.latitude)}, " +
                                "${String.format("%.4f", state.longitude)})"
                    } else {
                        getString(R.string.label_gps_ready)
                    }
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
            val statutVisible = binding.cardStatut.visibility == View.VISIBLE
            when (state) {
                is AlerteUiState.Idle -> {
                    binding.btnSos.isEnabled = true
                    binding.cardStatut.visibility = View.GONE
                    afficherEscalade(false)
                    binding.btnSmsSecours.visibility = View.GONE
                    binding.btnAppelerSecouriste.visibility = View.GONE
                    telSecouriste = null
                    statutCourant = null
                }
                is AlerteUiState.Loading -> {
                    binding.btnSos.isEnabled = false
                    binding.btnSos.alpha = 0.7f
                }
                is AlerteUiState.Success -> {
                    binding.btnSos.alpha = 1.0f
                    binding.cardStatut.visibility = View.VISIBLE
                    binding.btnAnnuler.isEnabled = true
                    // `Success` est une valeur « collante » : elle est re-livrée à chaque
                    // recréation du fragment (retour depuis l'onglet Carte) alors que le
                    // ViewModel survit. Mais elle ne porte que l'état initial « en_attente ».
                    // On consulte donc la dernière notification MQTT (qui, elle, suit la
                    // progression réelle) pour cette même alerte : si elle a déjà avancé,
                    // on affiche le vrai statut au lieu de retomber sur « en attente ».
                    val live = MqttManager.notification.value
                    val pourCetteAlerte = live != null && live.alerte_id == state.alerte.id
                    statutCourant = null
                    binding.btnSmsSecours.visibility = View.GONE
                    appliquerStatut(
                        if (pourCetteAlerte) live!!.statut else "en_attente",
                        if (pourCetteAlerte) live!!.secouriste?.telephone else null,
                        if (pourCetteAlerte) live!!.secouriste?.organisation else null
                    )
                    if (pourCetteAlerte && live!!.escalade == "aucun_secouriste" && statutCourant == "en_attente") {
                        afficherEscalade(true)
                    }
                }
                is AlerteUiState.Active -> {
                    // Alerte active retrouvée au lancement (ou retour d'onglet) : réafficher
                    // selon son statut réel. Cette réponse mes-alertes peut être en retard
                    // sur la réalité ; le garde-fou empêche tout retour en arrière.
                    binding.btnSos.isEnabled = true
                    binding.btnSos.alpha = 1.0f
                    binding.btnAnnuler.isEnabled = true
                    val a = state.alerte
                    // Restauration = simple amorçage : le garde-fou empêche d'écraser un
                    // statut temps réel plus récent (ex. clôture déjà reçue via MQTT).
                    binding.btnSmsSecours.visibility = View.GONE
                    appliquerStatut(a.statut, a.secouriste?.telephone, a.secouriste?.organisation)
                    if (a.escaladee && statutCourant == "en_attente") afficherEscalade(true)
                    // Si toujours prise en charge : reprendre le suivi du secouriste (carte +
                    // bouton appel) via MQTT, à partir des infos renvoyées par mes-alertes.
                    val sec = a.secouriste
                    val terminee = a.statut == "cloture" || a.statut == "annulee"
                    val priseEnCharge = sec != null && a.statut in setOf("en_cours", "en_route", "sur_place")
                    if (statutCourant == a.statut && (terminee || priseEnCharge)) {
                        MqttManager.restaurerSuivi(
                            NotificationCitoyen(
                                alerte_id = a.id,
                                statut = a.statut,
                                timestamp = null,
                                secouriste = sec
                            )
                        )
                    }
                }
                is AlerteUiState.EnAttenteReseau -> {
                    // Une seule alerte à la fois : pas de nouveau SOS tant que celle-ci
                    // n'est pas partie (ou annulée).
                    binding.btnSos.isEnabled = false
                    binding.btnSos.alpha = 0.5f
                    binding.cardStatut.visibility = View.VISIBLE
                    binding.tvAlerteStatut.text = getString(R.string.sos_en_attente_reseau)
                    binding.tvAlerteStatut.setTextColor(
                        ContextCompat.getColor(requireContext(), R.color.status_waiting)
                    )
                    binding.btnAnnuler.visibility = View.VISIBLE
                    binding.btnAnnuler.isEnabled = true
                    binding.tvAnnulerInfo.visibility = View.GONE
                    binding.btnAppelerSecouriste.visibility = View.GONE
                    afficherEscalade(false)
                    // Pas de réseau de données : le SMS peut encore passer.
                    val smsPossible = BuildConfig.SMS_SECOURS.isNotBlank() &&
                        viewModel.gpsState.value is GpsState.Ready
                    binding.btnSmsSecours.visibility = if (smsPossible) View.VISIBLE else View.GONE
                }
                is AlerteUiState.Annulation -> {
                    binding.cardStatut.visibility = View.VISIBLE
                    binding.btnAnnuler.isEnabled = false
                    binding.tvAlerteStatut.text = "Annulation en cours…"
                }
                is AlerteUiState.Annulee -> {
                    binding.cardStatut.visibility = View.GONE
                    afficherEscalade(false)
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
                    // Envoi impossible (souvent : pas de données) : proposer le SMS si un
                    // numéro de secours est configuré et qu'on a une position à transmettre.
                    val smsPossible = BuildConfig.SMS_SECOURS.isNotBlank() &&
                        viewModel.gpsState.value is GpsState.Ready
                    binding.btnSmsSecours.visibility = if (smsPossible) View.VISIBLE else View.GONE
                }
            }
            // Avec une grande police, le résultat du SOS peut apparaître hors écran.
            val carte = binding.cardStatut
            if (!statutVisible && carte.visibility == View.VISIBLE) {
                carte.doOnPreDraw {
                    carte.requestRectangleOnScreen(Rect(0, 0, carte.width, carte.height), true)
                }
            }
        }
    }

    /** Affiche le statut courant de l'alerte (poussé en temps réel par le backend). */
    private fun afficherStatutTempsReel(statut: String) {
        binding.cardStatut.visibility = View.VISIBLE
        val libelle = getString(StatutAlerteUi.libelle(statut))
        binding.tvAlerteStatut.text = when (statut) {
            "en_attente" -> "Alerte envoyée - en attente de prise en charge"
            "en_cours"  -> "Un secouriste a pris en charge votre alerte"
            "en_route"  -> "Le secouriste est en route"
            "sur_place" -> "Le secouriste est sur place"
            "cloture"   -> "Alerte clôturée - intervention terminée"
            "annulee"   -> "Alerte annulée"
            else        -> libelle
        }
        binding.tvAlerteStatut.setTextColor(
            ContextCompat.getColor(requireContext(), StatutAlerteUi.couleur(statut))
        )

        // Un secouriste a pris l'alerte (ou elle est terminée) : plus d'escalade.
        if (statut != "en_attente") afficherEscalade(false)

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

    private var confirmationSos: AlertDialog? = null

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

        // Déclenchement par MAINTIEN PROLONGÉ (3 s) : un simple tap ne fait rien, pour
        // éviter les envois accidentels (poche, enfant qui joue…). Un anneau se remplit.
        // TalkBack et le clavier envoient un clic sans maintien tactile.
        binding.btnSos.setOnClickListener {
            if (confirmationSos?.isShowing == true || debutMaintienSos != 0L) return@setOnClickListener
            confirmationSos = MaterialAlertDialogBuilder(requireContext())
                .setTitle(R.string.sos_confirmation_titre)
                .setMessage(R.string.sos_confirmation_message)
                .setNegativeButton(R.string.annuler, null)
                .setPositiveButton(R.string.sos_confirmation_envoyer) { _, _ ->
                    if (_binding?.btnSos?.isEnabled == true && isResumed) declencherEnvoiSos()
                }
                .setOnDismissListener { confirmationSos = null }
                .show()
        }
        binding.btnSos.setOnTouchListener { v, event ->
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> { v.isPressed = true; demarrerMaintienSos(); true }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    v.isPressed = false; annulerMaintienSos(); true
                }
                else -> false
            }
        }

        binding.btnAnnuler.setOnClickListener {
            // Annule réellement l'alerte côté backend (sinon elle reste « en attente »).
            viewModel.annuler()
        }

        binding.btnAppelerSecouriste.setOnClickListener {
            requireContext().appeler(telSecouriste)
        }

        binding.btnSmsSecours.setOnClickListener { envoyerParSms() }
    }

    // ── Escalade : aucun secouriste disponible ──────────────────────────────────

    private fun afficherEscalade(visible: Boolean) {
        val b = _binding ?: return
        b.layoutEscalade.visibility = if (visible) View.VISIBLE else View.GONE
        if (visible) viewModel.chargerNumerosUrgence()
    }

    /** Un bouton d'appel par numéro configuré côté serveur (aucun numéro n'est codé en dur). */
    private fun afficherNumerosUrgence(numeros: List<NumeroUrgence>) {
        val b = _binding ?: return
        b.layoutNumerosUrgence.removeAllViews()
        b.tvEscaladeAppeler.visibility = if (numeros.isEmpty()) View.GONE else View.VISIBLE
        for (n in numeros) {
            val bouton = MaterialButton(
                requireContext(), null, com.google.android.material.R.attr.materialButtonOutlinedStyle
            ).apply {
                text = "${n.libelle} : ${n.numero}"
                setOnClickListener { requireContext().appeler(n.numero) }
            }
            b.layoutNumerosUrgence.addView(bouton)
        }
    }

    // ── Repli SMS quand l'envoi par Internet échoue ─────────────────────────────

    private fun envoyerParSms() {
        val gps = viewModel.gpsState.value as? GpsState.Ready ?: return
        val type = when (viewModel.typeIncident.value) {
            "securite" -> "Sécurité"
            "incendie" -> "Incendie"
            "accident" -> "Accident"
            else       -> "Médical"
        }
        val description = binding.etDescription.text?.toString()?.trim().orEmpty()
        val texte = getString(
            R.string.sms_alerte, type,
            String.format(Locale.US, "%.5f", gps.latitude),
            String.format(Locale.US, "%.5f", gps.longitude),
            description
        ).trim()
        val intent = Intent(Intent.ACTION_SENDTO, Uri.parse("smsto:${BuildConfig.SMS_SECOURS}"))
            .putExtra("sms_body", texte)
        try {
            startActivity(intent)
        } catch (e: ActivityNotFoundException) {
            Toast.makeText(requireContext(), R.string.sms_indisponible, Toast.LENGTH_SHORT).show()
        }
    }

    // ── Maintien prolongé du bouton SOS (3 s) ──────────────────────────────────

    /** Démarre le remplissage de l'anneau ; au bout de 3 s, envoie l'alerte. */
    private fun demarrerMaintienSos() {
        binding.btnSos.removeCallbacks(suiviMaintienSos)
        sosComplet = false
        debutMaintienSos = SystemClock.uptimeMillis()
        binding.progressSos.progress = 0
        binding.progressSos.visibility = View.VISIBLE
        binding.btnSos.postOnAnimation(suiviMaintienSos)
    }

    /** Relâché avant la fin : on annule, rien n'est envoyé. */
    private fun annulerMaintienSos() {
        if (sosComplet) return // déjà parti à 100 %
        debutMaintienSos = 0L
        val b = _binding ?: return
        b.btnSos.removeCallbacks(suiviMaintienSos)
        b.progressSos.apply { progress = 0; visibility = View.INVISIBLE }
    }

    private fun declencherEnvoiSos() {
        debutMaintienSos = 0L
        binding.progressSos.visibility = View.INVISIBLE
        binding.progressSos.progress = 0
        binding.btnSos.isPressed = false
        binding.btnSos.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
        val description = binding.etDescription.text?.toString()?.trim()?.ifBlank { null }
        viewModel.envoyerAlerte(description)
    }

    /** Affiche le bouton « Appeler » uniquement si l'alerte est prise en charge et qu'on a un numéro. */
    private fun majBoutonAppel(statut: String) {
        val visible = statut in setOf("en_cours", "en_route", "sur_place") && !telSecouriste.isNullOrBlank()
        binding.btnAppelerSecouriste.visibility = if (visible) View.VISIBLE else View.GONE
    }

    /** Mentionne la maison mère du secouriste à la suite du statut, si prise en charge + connue. */
    private fun afficherOrganisation(statut: String, organisation: String?) {
        if (statut in setOf("en_cours", "en_route", "sur_place") && !organisation.isNullOrBlank()) {
            binding.tvAlerteStatut.text = "${binding.tvAlerteStatut.text} - $organisation"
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
            // Repli immédiat sur la dernière position connue : sans elle, le SOS restait
            // désactivé jusqu'au premier point GPS, parfois plusieurs minutes en intérieur.
            // Le flux régulier la remplace dès qu'un point plus récent arrive.
            fusedLocationClient.lastLocation.addOnSuccessListener { derniere ->
                if (derniere != null && viewModel.gpsState.value is GpsState.Searching) {
                    viewModel.setGpsPosition(derniere.latitude, derniere.longitude)
                }
            }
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
        confirmationSos?.dismiss()
        confirmationSos = null
        super.onDestroyView()
        debutMaintienSos = 0L
        binding.btnSos.removeCallbacks(suiviMaintienSos)
        locationCallback?.let { fusedLocationClient.removeLocationUpdates(it) }
        _binding = null
    }

    private companion object {
        const val DUREE_MAINTIEN_SOS_MS = 3_000L
    }
}
