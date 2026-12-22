package com.lushi.citoyenne.ui.common

import androidx.annotation.ColorRes
import androidx.annotation.StringRes
import com.lushi.citoyenne.R

/**
 * Présentation d'un statut d'invitation de proche (libellé + couleur).
 * Codes backend : `invite | accepte | refuse | revoque`.
 */
object StatutProcheUi {

    @StringRes
    fun libelle(statut: String): Int = when (statut) {
        "accepte" -> R.string.proches_statut_accepte
        "refuse"  -> R.string.proches_statut_refuse
        "revoque" -> R.string.proches_statut_revoque
        else      -> R.string.proches_statut_invite
    }

    @ColorRes
    fun couleur(statut: String): Int = when (statut) {
        "accepte" -> R.color.green_confirm
        "refuse"  -> R.color.status_closed
        "revoque" -> R.color.status_closed
        else      -> R.color.avertissement_texte
    }

    /** Fond clair assorti pour les pastilles douces (fond pâle + texte [couleur]). */
    @ColorRes
    fun couleurFond(statut: String): Int = when (statut) {
        "accepte" -> R.color.green_light
        "refuse"  -> R.color.status_closed_bg
        "revoque" -> R.color.status_closed_bg
        else      -> R.color.status_waiting_bg
    }
}