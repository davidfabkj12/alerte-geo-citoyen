package com.lushi.citoyenne.ui.alerte

import androidx.lifecycle.LiveData
import androidx.lifecycle.MutableLiveData
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.lushi.citoyenne.data.model.AlerteData
import com.lushi.citoyenne.data.model.AlerteHistorique
import com.lushi.citoyenne.data.model.NumeroUrgence
import com.lushi.citoyenne.data.repository.AlerteRepository
import com.lushi.citoyenne.data.repository.AuthResult
import kotlinx.coroutines.launch

sealed class AlerteUiState {
    object Idle : AlerteUiState()
    object Loading : AlerteUiState()
    data class Success(val alerte: AlerteData) : AlerteUiState()
    // Alerte active retrouvée au lancement (app redémarrée) — à réafficher telle quelle.
    data class Active(val alerte: AlerteHistorique) : AlerteUiState()
    object Annulation : AlerteUiState()
    object Annulee : AlerteUiState()
    data class Error(val message: String) : AlerteUiState()
}

sealed class GpsState {
    object Searching : GpsState()
    data class Ready(val latitude: Double, val longitude: Double) : GpsState()
    object Unavailable : GpsState()
}

class AlerteViewModel(private val repository: AlerteRepository) : ViewModel() {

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
     * Au lancement (ou recréation du fragment), récupère l'éventuelle alerte encore
     * active du citoyen pour réafficher son statut + le bouton Annuler. Sans effet si
     * aucune alerte active (on reste à l'état Idle). Silencieux en cas d'erreur réseau :
     * ce n'est pas bloquant pour pouvoir déclencher une nouvelle alerte.
     */
    fun restaurerAlerteActive() {
        // Ne pas écraser une alerte déjà suivie dans cette session.
        if (alerteEnCoursId != null) return
        viewModelScope.launch {
            val result = repository.mesAlertes()
            if (result is AuthResult.Success) {
                // mes-alertes est trié du plus récent au plus ancien côté backend.
                val active = result.data.firstOrNull { it.statut !in statutsTermines }
                if (active != null && alerteEnCoursId == null) {
                    alerteEnCoursId = active.id
                    _uiState.value = AlerteUiState.Active(active)
                }
            }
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

    fun setGpsPosition(latitude: Double, longitude: Double) {
        _gpsState.value = GpsState.Ready(latitude, longitude)
    }

    fun setGpsUnavailable() {
        _gpsState.value = GpsState.Unavailable
    }

    fun setTypeIncident(type: String) {
        _typeIncident.value = type
    }

    fun envoyerAlerte(description: String? = null) {
        val gps = _gpsState.value
        if (gps !is GpsState.Ready) {
            _uiState.value = AlerteUiState.Error("Position GPS non disponible")
            return
        }

        _uiState.value = AlerteUiState.Loading

        viewModelScope.launch {
            when (val result = repository.creerAlerte(
                latitude = gps.latitude,
                longitude = gps.longitude,
                typeIncident = _typeIncident.value ?: "medical",
                description = description
            )) {
                is AuthResult.Success -> {
                    alerteEnCoursId = result.data.id
                    _uiState.value = AlerteUiState.Success(result.data)
                }
                is AuthResult.Error -> _uiState.value = AlerteUiState.Error(result.message)
            }
        }
    }

    /** Annule l'alerte en cours côté backend (sinon elle reste « en attente »). */
    fun annuler() {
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

/** Fournit un [AlerteViewModel] avec sa dépendance (repository). */
class AlerteViewModelFactory(
    private val repository: AlerteRepository
) : ViewModelProvider.Factory {
    @Suppress("UNCHECKED_CAST")
    override fun <T : ViewModel> create(modelClass: Class<T>): T {
        return AlerteViewModel(repository) as T
    }
}