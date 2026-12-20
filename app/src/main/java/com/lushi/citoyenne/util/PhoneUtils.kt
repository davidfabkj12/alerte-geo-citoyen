package com.lushi.citoyenne.util

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import com.lushi.citoyenne.R

/**
 * Ouvre le composeur téléphonique pré-rempli avec [numero].
 * Utilise `ACTION_DIAL` (et non `ACTION_CALL`) : aucune permission requise,
 * l'utilisateur déclenche lui-même l'appel.
 */
fun Context.appeler(numero: String?) {
    if (numero.isNullOrBlank()) {
        Toast.makeText(this, R.string.numero_indisponible, Toast.LENGTH_SHORT).show()
        return
    }
    val intent = Intent(Intent.ACTION_DIAL, Uri.parse("tel:$numero"))
    if (intent.resolveActivity(packageManager) != null) {
        try {
            startActivity(intent)
            return
        } catch (_: ActivityNotFoundException) {
            // Le composeur peut disparaître entre la vérification et le lancement.
        }
    }
    Toast.makeText(this, R.string.composeur_indisponible, Toast.LENGTH_SHORT).show()
}
