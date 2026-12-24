package com.lushi.citoyenne.ui.alerte

import androidx.annotation.StringRes
import com.lushi.citoyenne.R

/** Ce que l'utilisateur peut faire pour rendre sa position disponible. */
enum class ActionLocalisation(@StringRes val libelle: Int) {
    AUTORISER(R.string.loc_action_autoriser),
    AUTORISER_PRECISE(R.string.loc_action_autoriser_precise),
    OUVRIR_PARAMETRES_APPLI(R.string.loc_action_parametres),
    OUVRIR_PARAMETRES_LOCALISATION(R.string.loc_action_activer)
}

/**
 * Message de localisation (null : rien à signaler), action proposée s'il y en a une, et
 * numéros d'urgence à proposer quand aucune position ne peut être obtenue.
 */
data class PresentationLocalisation(
    @StringRes val message: Int?,
    val action: ActionLocalisation?,
    val numerosUrgence: Boolean = false
) {
    /**
     * L'encadré n'apparaît que si l'utilisateur peut agir. Une simple information s'écrit
     * sous le bouton SOS, qui ne se déplace donc pas quand la position arrive ou vieillit.
     */
    val encadre: Boolean get() = action != null || numerosUrgence
}

fun presentationLocalisation(etat: GpsState): PresentationLocalisation = when (etat) {
    is GpsState.Searching -> PresentationLocalisation(R.string.label_gps_searching, null)
    is GpsState.Ready ->
        if (etat.approximative) {
            PresentationLocalisation(R.string.loc_position_approximative, ActionLocalisation.AUTORISER_PRECISE)
        } else {
            PresentationLocalisation(null, null)
        }
    is GpsState.PermissionRefusee -> PresentationLocalisation(
        R.string.loc_permission_refusee,
        if (etat.definitive) ActionLocalisation.OUVRIR_PARAMETRES_APPLI else ActionLocalisation.AUTORISER,
        numerosUrgence = true
    )
    is GpsState.LocalisationCoupee -> PresentationLocalisation(
        R.string.loc_desactivee, ActionLocalisation.OUVRIR_PARAMETRES_LOCALISATION, numerosUrgence = true
    )
    is GpsState.Unavailable -> PresentationLocalisation(R.string.error_gps, null, numerosUrgence = true)
}

/**
 * Le SOS tactile n'est actif qu'avec une position et quand l'état de l'alerte le permet.
 * Les deux conditions viennent de deux flux différents (position, alerte) : les combiner
 * ici évite que l'un réactive le bouton sans tenir compte de l'autre.
 */
fun sosActivable(gps: GpsState?, autoriseParAlerte: Boolean): Boolean =
    gps is GpsState.Ready && autoriseParAlerte

/** Prochaine minute affichée ou première milliseconde passé le seuil, même sans nouveau point. */
data class AgePosition(@StringRes val message: Int?, val minutes: Long?, val prochainCalculMs: Long?)

fun agePosition(mesureeA: Long?, maintenant: Long): AgePosition {
    if (mesureeA == null || mesureeA <= 0 || mesureeA > maintenant) {
        return AgePosition(R.string.loc_age_inconnu, null, null)
    }
    val age = maintenant - mesureeA
    val seuil = 2 * 60_000L
    return if (age <= seuil) AgePosition(null, null, seuil - age + 1)
    else AgePosition(R.string.loc_position_ancienne, age / 60_000, 60_000 - age % 60_000)
}
