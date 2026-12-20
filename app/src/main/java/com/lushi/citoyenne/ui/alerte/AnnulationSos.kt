package com.lushi.citoyenne.ui.alerte

/**
 * Le bouton d'annulation demande une confirmation quand il retire une vraie alerte :
 * envoyée ([AlerteUiState.Success], [AlerteUiState.Active]) ou gardée sur le téléphone
 * en attendant le réseau ([AlerteUiState.EnAttenteReseau]). Après un échec d'envoi, le
 * même bouton affiche « Fermer » et ne fait que masquer la carte : pas de confirmation.
 */
fun annulationAConfirmer(etat: AlerteUiState?): Boolean =
    etat is AlerteUiState.Success || etat is AlerteUiState.Active ||
        etat is AlerteUiState.EnAttenteReseau
