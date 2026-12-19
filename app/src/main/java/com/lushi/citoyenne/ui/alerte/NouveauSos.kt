package com.lushi.citoyenne.ui.alerte

/**
 * Une seule alerte à la fois : un nouveau SOS n'est permis que sans alerte suivie
 * ([statut] null) ou quand l'alerte suivie est terminée (clôturée ou annulée).
 */
fun nouveauSosPermis(statut: String?): Boolean =
    statut == null || statut == "cloture" || statut == "annulee"
