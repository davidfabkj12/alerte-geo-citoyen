package com.lushi.citoyenne.ui.alerte

import androidx.annotation.StringRes
import com.lushi.citoyenne.R

/**
 * Titre de la carte de suivi. Un SOS encore gardé sur le téléphone
 * ([AlerteUiState.EnAttenteReseau]) n'est pas « en cours » : personne ne l'a reçu.
 * Un échec d'envoi ou une alerte terminée remplacent ensuite ce titre.
 */
@StringRes
fun titreStatut(etat: AlerteUiState): Int =
    if (etat is AlerteUiState.EnAttenteReseau) R.string.titre_sos_en_attente
    else R.string.titre_alerte_en_cours
