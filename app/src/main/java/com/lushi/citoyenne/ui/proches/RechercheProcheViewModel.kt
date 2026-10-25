package com.lushi.citoyenne.ui.proches

import androidx.lifecycle.LiveData
import androidx.lifecycle.MutableLiveData
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.lushi.citoyenne.data.model.CitoyenRecherche
import com.lushi.citoyenne.data.repository.AuthResult
import com.lushi.citoyenne.data.repository.ProcheRepository
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** Écran de recherche de citoyens à inviter comme proches. */
class RechercheProcheViewModel(private val repository: ProcheRepository) : ViewModel() {

    private val _resultats = MutableLiveData<List<CitoyenRecherche>>(emptyList())
    val resultats: LiveData<List<CitoyenRecherche>> = _resultats

    private val _chargement = MutableLiveData(false)
    val chargement: LiveData<Boolean> = _chargement

    // Message d'erreur réseau/serveur de la recherche (l'état « invite » et « aucun
    // résultat » est calculé côté écran à partir des résultats et du terme saisi).
    private val _erreur = MutableLiveData<String?>(null)
    val erreur: LiveData<String?> = _erreur

    // Identifiants déjà invités dans cette session → bouton « Invité » désactivé.
    private val _invites = MutableLiveData<Set<String>>(emptySet())
    val invites: LiveData<Set<String>> = _invites

    private val _message = MutableLiveData<String?>()
    val message: LiveData<String?> = _message

    private var rechercheJob: Job? = null

    /** Recherche avec anti-rebond : on attend une courte pause de frappe avant d'appeler l'API. */
    fun rechercher(terme: String) {
        rechercheJob?.cancel()
        val q = terme.trim()
        _erreur.value = null
        if (q.length < 2) {
            _resultats.value = emptyList()
            _chargement.value = false
            return
        }
        rechercheJob = viewModelScope.launch {
            delay(300) // anti-rebond
            _chargement.value = true
            when (val r = repository.rechercher(q)) {
                is AuthResult.Success -> _resultats.value = r.data
                is AuthResult.Error -> {
                    _resultats.value = emptyList()
                    _erreur.value = r.message
                }
            }
            _chargement.value = false
        }
    }

    fun inviter(citoyen: CitoyenRecherche) {
        viewModelScope.launch {
            when (val r = repository.inviterParId(citoyen.id)) {
                is AuthResult.Success -> {
                    _invites.value = (_invites.value ?: emptySet()) + citoyen.id
                    _message.value = r.data
                }
                is AuthResult.Error -> _message.value = r.message
            }
        }
    }

    fun messageConsomme() { _message.value = null }
}

class RechercheProcheViewModelFactory(
    private val repository: ProcheRepository
) : ViewModelProvider.Factory {
    @Suppress("UNCHECKED_CAST")
    override fun <T : ViewModel> create(modelClass: Class<T>): T {
        return RechercheProcheViewModel(repository) as T
    }
}