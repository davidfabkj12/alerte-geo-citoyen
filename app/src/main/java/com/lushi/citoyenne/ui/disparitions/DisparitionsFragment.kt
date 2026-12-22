package com.lushi.citoyenne.ui.disparitions

import android.content.Intent
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Bundle
import android.view.View
import android.widget.*
import androidx.core.view.ViewCompat
import androidx.fragment.app.Fragment
import androidx.lifecycle.lifecycleScope
import androidx.navigation.fragment.findNavController
import com.google.android.material.button.MaterialButton
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.lushi.citoyenne.R
import kotlinx.coroutines.*
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.*

internal fun ageAffiche(age: Int) = if (age > 1) "$age ans" else "$age an"

internal fun choixVille(fragment: Fragment, bouton: Button, actualiser: () -> Unit = {}) {
    val ctx = bouton.context
    val api = DisparitionsApi.ouvrir(ctx)
    val scope = fragment.viewLifecycleOwner.lifecycleScope
    var ville: String? = null
    fun afficher() {
        bouton.text = "Ville des alertes · " + (ville ?: "Choisir")
        bouton.isEnabled = true
    }
    fun erreur() {
        bouton.text = "Ville indisponible · Réessayer"
        bouton.isEnabled = true
    }
    bouton.isEnabled = false
    scope.launch {
        try {
            val id = api.profil().data.ville_id
            if (id != null) ville = api.villes().data.find { it.id == id }?.nom
            afficher()
        } catch (e: CancellationException) { throw e } catch (_: Exception) { erreur() }
    }
    bouton.setOnClickListener {
        bouton.isEnabled = false
        scope.launch {
            try {
                val villes = api.villes().data
                afficher()
                val options = villes.map { it.nom } + "Ne plus suivre de ville"
                MaterialAlertDialogBuilder(ctx).setTitle("Ville des alertes de disparition")
                    .setItems(options.toTypedArray()) { _, index ->
                        val choix = villes.getOrNull(index)
                        bouton.isEnabled = false
                        scope.launch {
                            try {
                                val json = JSONObject().put("ville_id", choix?.id ?: JSONObject.NULL)
                                api.choisir(json.toString().toRequestBody("application/json".toMediaType()))
                                ville = choix?.nom
                                afficher()
                                NotificationsDisparitions.synchroniser(ctx, effacer = true)
                                actualiser()
                            } catch (e: CancellationException) { throw e } catch (_: Exception) { erreur() }
                        }
                    }.setNegativeButton("Annuler", null).show()
            } catch (e: CancellationException) { throw e } catch (_: Exception) { erreur() }
        }
    }
}

internal fun LinearLayout.ligne(libelle: String, titre: Boolean = false): TextView {
    val vue = TextView(context)
    vue.text = libelle
    vue.textSize = if (titre) 20f else 16f
    vue.setTextColor(context.getColor(R.color.text_primary))
    val marge = (resources.displayMetrics.density * 6).toInt()
    vue.setPadding(0, marge, 0, marge)
    if (titre) {
        vue.setTypeface(null, android.graphics.Typeface.BOLD)
        ViewCompat.setAccessibilityHeading(vue, true)
    }
    addView(vue)
    return vue
}

internal fun LinearLayout.action(libelle: String, clic: () -> Unit): MaterialButton {
    val bouton = MaterialButton(context, null, com.google.android.material.R.attr.materialButtonOutlinedStyle)
    bouton.text = libelle
    bouton.setTextColor(context.getColor(R.color.text_primary))
    bouton.cornerRadius = (14 * resources.displayMetrics.density).toInt()
    bouton.minimumHeight = (56 * resources.displayMetrics.density).toInt()
    bouton.setOnClickListener { clic() }
    addView(bouton, -1, -2)
    return bouton
}

class DisparitionsFragment : Fragment(R.layout.fragment_disparitions) {
    private var chargement: Job? = null
    private var detail: androidx.appcompat.app.AlertDialog? = null

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        choixVille(this, view.findViewById(R.id.choix_ville)) { charger() }
        view.findViewById<View>(R.id.declarer).setOnClickListener { findNavController().navigate(R.id.declaration) }
        view.findViewById<View>(R.id.actualiser).setOnClickListener { charger() }
        NotificationsDisparitions.changement.observe(viewLifecycleOwner) {
            detail?.dismiss()
            charger()
        }
        findNavController().currentBackStackEntry?.savedStateHandle?.remove<String>("depot")?.let {
            view.findViewById<TextView>(R.id.resultat_depot).apply {
                text = it
                visibility = View.VISIBLE
            }
        }
    }

    override fun onResume() {
        super.onResume()
        charger()
    }

    override fun onStop() {
        chargement?.cancel()
        detail?.dismiss()
        view?.findViewById<LinearLayout>(R.id.fiches)?.removeAllViews()
        super.onStop()
    }

    private fun charger() {
        val liste = requireView().findViewById<LinearLayout>(R.id.fiches)
        val api = DisparitionsApi.ouvrir(requireContext())
        chargement?.cancel()
        liste.removeAllViews()
        val etat = liste.ligne("Chargement des signalements…")
        etat.accessibilityLiveRegion = View.ACCESSIBILITY_LIVE_REGION_POLITE
        chargement = viewLifecycleOwner.lifecycleScope.launch {
            try {
                val profil = api.profil().data
                if (profil.ville_id == null) {
                    etat.text = "Choisissez une ville pour consulter ses signalements."
                    return@launch
                }
                val fiches = api.liste().data
                NotificationsDisparitions.reconcilier(requireContext(), fiches.map { it.id }.toSet())
                etat.text = if (fiches.isEmpty()) "Aucune disparition en cours dans cette ville."
                    else "Signalements en cours · " + fiches.size
                if (!NotificationsDisparitions.disponible(requireContext())) {
                    liste.ligne("Notifications indisponibles sur cette version. Utilisez Actualiser.")
                }
                fiches.forEach { fiche ->
                    val mention = if (fiche.statut == "non_verifiee") "Signalement non encore vérifié" else "Signalement validé"
                    liste.action("${fiche.prenom} · ${ageAffiche(fiche.age)}\n${mention}\n${fiche.dernier_lieu}") {
                        afficher(api, fiche.id)
                    }
                }
            } catch (e: CancellationException) { throw e }
            catch (_: Exception) { etat.text = "Chargement impossible. Vérifiez votre connexion puis actualisez." }
        }
    }

    private fun afficher(api: DisparitionsApi, id: String) {
        if (detail != null) return
        val ctx = requireContext()
        val contenu = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            val marge = (20 * resources.displayMetrics.density).toInt()
            setPadding(marge, marge, marge, marge)
        }
        val etat = contenu.ligne("Vérification de la fiche…")
        etat.accessibilityLiveRegion = View.ACCESSIBILITY_LIVE_REGION_POLITE
        val fenetre = MaterialAlertDialogBuilder(ctx)
            .setView(ScrollView(ctx).apply { addView(contenu) })
            .setPositiveButton("Fermer", null).show()
        detail = fenetre
        val job = viewLifecycleOwner.lifecycleScope.launch {
            try {
                val f = api.fiche(id).data
                etat.text = if (f.statut == "non_verifiee") "Signalement non encore vérifié" else "Signalement validé"
                contenu.ligne("${f.prenom} · ${ageAffiche(f.age)}", true)
                val date = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss.SSSX", Locale.US).parse(f.disparition_at)
                contenu.ligne("Dernier lieu connu · ${f.dernier_lieu}")
                contenu.ligne(getString(R.string.disparition_date,
                    SimpleDateFormat("dd/MM/yyyy à HH:mm", Locale.FRANCE).format(date!!)))
                contenu.ligne(f.signalement)
                val photo = ImageView(ctx).apply { contentDescription = "Portrait de " + f.prenom; adjustViewBounds = true }
                contenu.addView(photo, -1, (220 * resources.displayMetrics.density).toInt())
                contenu.ligne("Ne versez jamais d’argent à un inconnu.")
                f.contacts().forEach { (nom, numero) ->
                    contenu.action("Appeler · ${nom} · ${numero}") {
                        val appel = Intent(Intent.ACTION_DIAL, Uri.fromParts("tel", numero, null))
                        try { startActivity(appel) } catch (_: android.content.ActivityNotFoundException) {
                            Toast.makeText(ctx, "Téléphone indisponible", Toast.LENGTH_LONG).show()
                        }
                    }
                }
                val image = withContext(Dispatchers.IO) {
                    api.photo(id).use { BitmapFactory.decodeStream(it.byteStream()) }
                }
                if (image == null) contenu.ligne("Portrait indisponible") else photo.setImageBitmap(image)
            } catch (e: CancellationException) { throw e }
            catch (_: Exception) {
                contenu.removeAllViews()
                contenu.ligne("Fiche indisponible. Fermez puis actualisez la liste.")
            }
        }
        fenetre.setOnDismissListener { job.cancel(); detail = null }
    }
}
