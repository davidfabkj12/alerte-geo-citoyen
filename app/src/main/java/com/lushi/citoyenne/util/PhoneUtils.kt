package com.lushi.citoyenne.util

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
        startActivity(intent)
    } else {
        Toast.makeText(this, R.string.numero_indisponible, Toast.LENGTH_SHORT).show()
    }
}
