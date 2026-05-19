package com.lushi.citoyenne.ui.alerte

import androidx.lifecycle.LiveData
import androidx.lifecycle.MutableLiveData
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.lushi.citoyenne.data.model.AlerteData
import com.lushi.citoyenne.data.repository.AlerteRepository
import com.lushi.citoyenne.data.repository.AuthResult
import kotlinx.coroutines.launch

sealed class AlerteUiState {
    object Idle : AlerteUiState()
    object Loading : AlerteUiState()
    data class Success(val alerte: AlerteData) : AlerteUiState()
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
                is AuthResult.Success -> _uiState.value = AlerteUiState.Success(result.data)
                is AuthResult.Error   -> _uiState.value = AlerteUiState.Error(result.message)
            }
        }
    }

    fun reset() {
        _uiState.value = AlerteUiState.Idle
    }
}