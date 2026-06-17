package com.lushi.citoyenne.ui.proches

import androidx.lifecycle.LiveData
import androidx.lifecycle.MutableLiveData
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.lushi.citoyenne.data.model.Invitation
import com.lushi.citoyenne.data.model.Proche
import com.lushi.citoyenne.data.repository.AuthResult
import com.lushi.citoyenne.data.repository.ProcheRepository
import kotlinx.coroutines.launch

class ProchesViewModel(private val repository: ProcheRepository) : ViewModel() {

    private companion object {
        // Statuts affichés dans « Mes proches » : acceptés + invitations en attente.
        val VIVANTS = setOf("accepte", "invite")
    }

    private val _proches = MutableLiveData<List<Proche>>(emptyList())
    val proches: LiveData<List<Proche>> = _proches

    private val _invitations = MutableLiveData<List<Invitation>>(emptyList())
    val invitations: LiveData<List<Invitation>> = _invitations

    private val _chargement = MutableLiveData(false)
    val chargement: LiveData<Boolean> = _chargement

    // Message ponctuel (erreur ou confirmation d'action) à afficher puis consommer.
    private val _message = MutableLiveData<String?>()
    val message: LiveData<String?> = _message

    // Erreur persistante du chargement de la liste (≠ message ponctuel) : pilote
    // l'affichage du panneau « Réessayer ». null tant que le chargement réussit.
    private val _erreurChargement = MutableLiveData<String?>()
    val erreurChargement: LiveData<String?> = _erreurChargement

    /** Recharge le réseau et les invitations reçues. */
    fun charger() {
        viewModelScope.launch {
            _chargement.value = true

            when (val r = repository.mesProches()) {
                is AuthResult.Success -> {
                    // Effacer l'erreur AVANT de poser la liste : l'observer de `proches`
                    // lit erreurChargement pour décider d'afficher l'état « aucun proche ».
                    _erreurChargement.value = null
                    // On n'affiche que les liens vivants : proches acceptés + invitations
                    // encore en attente. Les refusés/révoqués sont des entrées mortes.
                    _proches.value = r.data.filter { it.statut_invitation in VIVANTS }
                }
                // Échec du chargement de la liste → panneau Réessayer (pas un Toast fugace).
                is AuthResult.Error -> _erreurChargement.value = r.message
            }
            // L'échec des invitations ne doit pas masquer la liste des proches.
            (repository.invitationsRecues() as? AuthResult.Success)?.let {
                _invitations.value = it.data
            }

            _chargement.value = false
        }
    }

    fun inviter(email: String) = action { repository.inviter(email) }

    fun repondre(id: String, reponse: String) = action { repository.repondre(id, reponse) }

    fun retirer(id: String) = action { repository.retirer(id) }

    /** Exécute une action, affiche son message et recharge en cas de succès. */
    private fun action(bloc: suspend () -> AuthResult<String>) {
        viewModelScope.launch {
            when (val r = bloc()) {
                is AuthResult.Success -> {
                    _message.value = r.data
                    charger()
                }
                is AuthResult.Error -> _message.value = r.message
            }
        }
    }

    fun messageConsomme() {
        _message.value = null
    }
}

/** Fournit un [ProchesViewModel] avec sa dépendance (repository). */
class ProchesViewModelFactory(
    private val repository: ProcheRepository
) : ViewModelProvider.Factory {
    @Suppress("UNCHECKED_CAST")
    override fun <T : ViewModel> create(modelClass: Class<T>): T {
        return ProchesViewModel(repository) as T
    }
}