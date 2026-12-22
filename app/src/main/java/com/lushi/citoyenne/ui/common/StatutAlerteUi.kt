package com.lushi.citoyenne.ui.common

import androidx.annotation.ColorRes
import androidx.annotation.StringRes
import com.lushi.citoyenne.R

/**
 * Présentation d'un statut d'alerte (libellé + couleur), partagée entre l'écran
 * Alerte (suivi temps réel) et l'historique. Les codes proviennent du backend :
 * `en_attente | en_cours | en_route | sur_place | cloture | annulee`.
 */
object StatutAlerteUi {

    @StringRes
    fun libelle(statut: String): Int = when (statut) {
        "en_attente" -> R.string.statut_en_attente
        "en_cours"   -> R.string.statut_en_cours
        "en_route"   -> R.string.statut_en_route
        "sur_place"  -> R.string.statut_sur_place
        "cloture"    -> R.string.statut_cloture
        "annulee"    -> R.string.statut_annulee
        else         -> R.string.statut_en_attente
    }

    @ColorRes
    fun couleur(statut: String): Int = when (statut) {
        "en_attente" -> R.color.avertissement_texte
        "en_cours"   -> R.color.status_active
        "en_route"   -> R.color.status_enroute
        "sur_place"  -> R.color.status_onsite
        "cloture"    -> R.color.status_closed
        "annulee"    -> R.color.status_closed
        else         -> R.color.avertissement_texte
    }

    /** Fond clair assorti pour les pastilles de statut (chip doux : fond pâle + texte [couleur]). */
    @ColorRes
    fun couleurFond(statut: String): Int = when (statut) {
        "en_attente" -> R.color.status_waiting_bg
        "en_cours"   -> R.color.status_active_bg
        "en_route"   -> R.color.status_enroute_bg
        "sur_place"  -> R.color.status_onsite_bg
        "cloture"    -> R.color.status_closed_bg
        "annulee"    -> R.color.status_closed_bg
        else         -> R.color.status_waiting_bg
    }
}
