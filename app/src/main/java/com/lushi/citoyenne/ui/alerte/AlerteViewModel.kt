package com.lushi.citoyenne.ui.alerte

import androidx.lifecycle.LiveData
import androidx.lifecycle.MutableLiveData
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.lushi.citoyenne.data.local.SosEnAttente
import com.lushi.citoyenne.data.local.SosEnAttenteStore
import com.lushi.citoyenne.data.model.AlerteData
import com.lushi.citoyenne.data.model.AlerteHistorique
import com.lushi.citoyenne.data.model.NumeroUrgence
import com.lushi.citoyenne.data.repository.AlerteRepository
import com.lushi.citoyenne.data.repository.AuthResult
import com.lushi.citoyenne.envoi.PlanificateurSos
import com.lushi.citoyenne.util.DateUtils
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import java.util.UUID

sealed class AlerteUiState {
    object Idle : AlerteUiState()
    object Loading : AlerteUiState()
    data class Success(val alerte: AlerteData) : AlerteUiState()
    // Alerte active retrouvée au lancement (app redémarrée) — à réafficher telle quelle.
    data class Active(val alerte: AlerteHistorique) : AlerteUiState()
    // SOS déclenché sans réseau : enregistré sur le téléphone, envoi automatique au
    // retour du réseau (WorkManager).
    object EnAttenteReseau : AlerteUiState()
    object Annulation : AlerteUiState()
    object Annulee : AlerteUiState()
    // SOS envoyé en différé puis refusé par le serveur : le citoyen doit le savoir.
    data class RefusEnvoiDiffere(val message: String) : AlerteUiState()
    data class Error(val message: String) : AlerteUiState()
}

sealed class GpsState {
    object Searching : GpsState()
    /**
     * Position obtenue. [precisionM] : rayon d'incertitude annoncé par le téléphone ;
     * [mesureeA] : heure de la mesure (ms depuis 1970) ; [approximative] : seule la
     * position approximative est autorisée. Le SOS reste possible : mieux vaut une
     * alerte imprécise que pas d'alerte, et le secouriste est averti.
     */
    data class Ready(
        val latitude: Double,
        val longitude: Double,
        val precisionM: Float? = null,
        val mesureeA: Long? = null,
        val approximative: Boolean = false
    ) : GpsState()
    /**
     * Permission de position précise absente. [approximative] : seule la position
     * approximative est accordée. [definitive] : Android n'affichera plus la demande,
     * il faut passer par les paramètres de l'application.
     */
    data class PermissionRefusee(val definitive: Boolean) : GpsState()
    /** Localisation désactivée dans les réglages du téléphone. */
    object LocalisationCoupee : GpsState()
    object Unavailable : GpsState()
}

class AlerteViewModel(
    private val repository: AlerteRepository,
    private val sosEnAttente: SosEnAttenteStore,
    private val planificateur: PlanificateurSos
) : ViewModel() {

    private val _uiState = MutableLiveData<AlerteUiState>(AlerteUiState.Idle)
    val uiState: LiveData<AlerteUiState> = _uiState

    private val _gpsState = MutableLiveData<GpsState>(GpsState.Searching)
    val gpsState: LiveData<GpsState> = _gpsState

    private val _typeIncident = MutableLiveData("medical")
    val typeIncident: LiveData<String> = _typeIncident

    private val _numerosUrgence = MutableLiveData<List<NumeroUrgence>>(emptyList())
    /** Numéros d'urgence proposés quand aucun secouriste n'est disponible. */
    val numerosUrgence: LiveData<List<NumeroUrgence>> = _numerosUrgence
    private var numerosCharges = false

    // Id de l'alerte en cours, nécessaire pour l'annuler côté backend.
    private var alerteEnCoursId: String? = null

    // Statuts d'une alerte terminée (ni active, ni restaurable).
    private val statutsTermines = setOf("cloture", "annulee")

    /**
     * Au lancement (ou recréation du fragment) : un SOS encore en attente de réseau
     * est réaffiché (et son envoi reprogrammé) ; sinon on récupère l'éventuelle
     * alerte encore active côté serveur pour réafficher son statut + le bouton
     * Annuler. Silencieux en cas d'erreur réseau : ce n'est pas bloquant pour
     * pouvoir déclencher une nouvelle alerte.
     */
    fun restaurerAlerteActive() {
        // Ne pas écraser une alerte déjà suivie dans cette session.
        if (alerteEnCoursId != null) return
        if (sosEnAttente.lire() != null) {
            planificateur.planifier() // sans effet si déjà programmé
            _uiState.value = AlerteUiState.EnAttenteReseau
            return
        }
        val refus = sosEnAttente.lireRefus()
        viewModelScope.launch {
            val result = repository.mesAlertes()
            if (result is AuthResult.Success) {
                // mes-alertes est trié du plus récent au plus ancien côté backend.
                val active = result.data.firstOrNull { it.statut !in statutsTermines }
                if (active != null && alerteEnCoursId == null) {
                    // Une alerte suit déjà son cours : c'est elle qu'il faut montrer.
                    if (refus != null) sosEnAttente.effacerRefus()
                    alerteEnCoursId = active.id
                    _uiState.value = AlerteUiState.Active(active)
                } else if (refus != null) {
                    afficherRefus(refus)
                } else if (_uiState.value is AlerteUiState.EnAttenteReseau) {
                    _uiState.value = AlerteUiState.Idle
                }
            } else if (refus != null) {
                afficherRefus(refus)
            }
        }
    }

    private fun afficherRefus(message: String) {
        sosEnAttente.effacerRefus()
        // Un nouveau SOS lancé entre-temps passe avant l'ancien refus.
        val etat = _uiState.value
        if (etat is AlerteUiState.Idle || etat is AlerteUiState.EnAttenteReseau) {
            _uiState.value = AlerteUiState.RefusEnvoiDiffere(message)
        }
    }

    /**
     * L'envoi différé s'est terminé (réussi ou refusé) : on relit l'état réel. En
     * cas de succès, l'alerte active est retrouvée sur le serveur ; en cas de refus,
     * le SOS a été effacé et l'écran affiche le motif du refus.
     */
    fun surFinEnvoiDiffere() {
        if (_uiState.value !is AlerteUiState.EnAttenteReseau) return
        if (sosEnAttente.lire() != null) return // envoi pas encore abouti
        restaurerAlerteActive()
    }

    /** Relire le statut si le broker a perdu la session persistante pendant la coupure. */
    fun actualiserApresConnexion() {
        val id = alerteEnCoursId
        if (id == null) {
            if (_uiState.value is AlerteUiState.Idle) restaurerAlerteActive()
            return
        }
        val etat = _uiState.value
        if (etat !is AlerteUiState.Active && etat !is AlerteUiState.Success) return
        viewModelScope.launch {
            val resultat = repository.mesAlertes()
            if (resultat !is AuthResult.Success || alerteEnCoursId != id || _uiState.value !== etat) return@launch
            // Une clôture manquée doit aussi arrêter le suivi de cette alerte.
            val alerte = resultat.data.firstOrNull { it.id == id } ?: return@launch
            _uiState.value = AlerteUiState.Active(alerte)
        }
    }

    /** Charge (une fois) les numéros d'urgence configurés côté serveur. */
    fun chargerNumerosUrgence() {
        if (numerosCharges) return
        numerosCharges = true
        viewModelScope.launch {
            val numeros = repository.numerosUrgence()
            if (numeros.isEmpty()) numerosCharges = false // réessayer au prochain affichage
            _numerosUrgence.value = numeros
        }
    }

    fun setGpsPosition(
        latitude: Double,
        longitude: Double,
        precisionM: Float? = null,
        mesureeA: Long? = null,
        approximative: Boolean = false
    ) {
        _gpsState.value = GpsState.Ready(latitude, longitude, precisionM, mesureeA, approximative)
    }

    fun setGpsUnavailable() {
        _gpsState.value = GpsState.Unavailable
    }

    /** Change l'état de position. Une position déjà obtenue n'est pas effacée par une nouvelle recherche. */
    fun setGpsEtat(etat: GpsState) {
        if (_gpsState.value is GpsState.Ready && etat is GpsState.Searching) return
        _gpsState.value = etat
    }

    fun setTypeIncident(type: String) {
        _typeIncident.value = type
    }

    /**
     * Envoie le SOS. Il est d'abord mémorisé sur le téléphone avec une clé unique :
     * - reçu par le serveur → mémoire effacée, suivi normal ;
     * - échec RÉSEAU ou panne du serveur (5xx) → il reste mémorisé et partira
     *   automatiquement dès que possible (même app fermée) ; la clé évite tout doublon côté serveur ;
     * - refus du serveur (ex. une alerte déjà active) → effacé, erreur affichée.
     */
    fun envoyerAlerte(description: String? = null) {
        val gps = _gpsState.value
        if (gps !is GpsState.Ready) {
            _uiState.value = AlerteUiState.Error("Position GPS non disponible")
            return
        }

        val sos = SosEnAttente(
            cle = UUID.randomUUID().toString(),
            typeIncident = _typeIncident.value ?: "medical",
            latitude = gps.latitude,
            longitude = gps.longitude,
            description = description,
            declencheeAt = DateUtils.maintenantIso(),
            precisionM = gps.precisionM,
            positionAt = gps.mesureeA?.let { DateUtils.isoDepuis(it) }
        )
        sosEnAttente.sauver(sos)
        _uiState.value = AlerteUiState.Loading

        viewModelScope.launch {
            val result = try {
                repository.creerAlerte(
                    latitude = sos.latitude,
                    longitude = sos.longitude,
                    typeIncident = sos.typeIncident,
                    description = sos.description,
                    cleClient = sos.cle,
                    declencheeAt = sos.declencheeAt,
                    precisionM = sos.precisionM,
                    positionAt = sos.positionAt
                )
            } catch (e: CancellationException) {
                // Écran fermé pendant l'envoi : la tâche de fond prend le relais.
                planificateur.planifier()
                throw e
            }
            when (result) {
                is AuthResult.Success -> {
                    sosEnAttente.effacer()
                    alerteEnCoursId = result.data.id
                    _uiState.value = AlerteUiState.Success(result.data)
                }
                is AuthResult.Error -> if (result.reseau) {
                    planificateur.planifier()
                    _uiState.value = AlerteUiState.EnAttenteReseau
                } else {
                    sosEnAttente.effacer()
                    _uiState.value = AlerteUiState.Error(result.message)
                }
            }
        }
    }

    /**
     * Annule l'alerte en cours. Encore en attente de réseau : simple abandon local
     * (rien n'a atteint le serveur). Sinon, annulation côté backend (sinon elle
     * resterait « en attente »).
     */
    fun annuler() {
        if (_uiState.value is AlerteUiState.EnAttenteReseau) {
            planificateur.annuler()
            sosEnAttente.effacer()
            _uiState.value = AlerteUiState.Annulee
            return
        }
        val id = alerteEnCoursId
        if (id == null) {
            // Pas d'alerte connue (ex. erreur d'envoi) : simple retour à l'état initial.
            reset()
            return
        }
        _uiState.value = AlerteUiState.Annulation
        viewModelScope.launch {
            when (val result = repository.annulerAlerte(id)) {
                is AuthResult.Success -> {
                    alerteEnCoursId = null
                    _uiState.value = AlerteUiState.Annulee
                }
                is AuthResult.Error -> _uiState.value = AlerteUiState.Error(result.message)
            }
        }
    }

    fun reset() {
        alerteEnCoursId = null
        _uiState.value = AlerteUiState.Idle
    }
}

/** Fournit un [AlerteViewModel] avec ses dépendances. */
class AlerteViewModelFactory(
    private val repository: AlerteRepository,
    private val sosEnAttente: SosEnAttenteStore,
    private val planificateur: PlanificateurSos
) : ViewModelProvider.Factory {
    @Suppress("UNCHECKED_CAST")
    override fun <T : ViewModel> create(modelClass: Class<T>): T {
        return AlerteViewModel(repository, sosEnAttente, planificateur) as T
    }
}
