package com.lushi.citoyenne.ui.disparitions

import android.app.DatePickerDialog
import android.app.TimePickerDialog
import android.graphics.BitmapFactory
import android.os.Bundle
import android.view.View
import androidx.activity.addCallback
import androidx.activity.result.contract.ActivityResultContracts
import androidx.fragment.app.Fragment
import androidx.fragment.app.viewModels
import androidx.lifecycle.*
import androidx.navigation.fragment.findNavController
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.lushi.citoyenne.R
import com.lushi.citoyenne.databinding.FragmentDeclarationBinding
import kotlinx.coroutines.*
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MultipartBody
import okhttp3.RequestBody.Companion.toRequestBody
import retrofit2.HttpException
import java.text.SimpleDateFormat
import java.util.*

internal const val MAX_PHOTO = 5 * 1024 * 1024

internal fun formulaire(champs: Map<String, String>, portrait: ByteArray): MultipartBody {
    val corps = MultipartBody.Builder().setType(MultipartBody.FORM)
    champs.forEach { (cle, valeur) -> corps.addFormDataPart(cle, valeur) }
    return corps.addFormDataPart("photo", "portrait", portrait.toRequestBody("application/octet-stream".toMediaType())).build()
}

// Garder le brouillon en mémoire pendant une rotation, sans écrire le portrait sur disque.
class DeclarationModele : ViewModel() {
    var ville: Ville? = null
    var date: Date? = null
    var portrait: ByteArray? = null
    val message = MutableLiveData("")
    val enCours = MutableLiveData(false)
    val resultat = MutableLiveData<String>()

    fun envoyer(api: DisparitionsApi, corps: MultipartBody) {
        if (enCours.value == true || resultat.value != null) return
        enCours.value = true
        message.value = "Envoi en cours…"
        viewModelScope.launch {
            try {
                val depot = api.declarer(corps).data
                resultat.value = when (depot.statut) {
                    "non_verifiee" -> "Signalement reçu. Fiche visible dans la ville, en attente de vérification."
                    else -> "Signalement reçu. La diffusion attend la validation."
                }
            } catch (e: CancellationException) { throw e }
            catch (e: HttpException) {
                message.value = if (e.code() in listOf(400, 413)) "Vérifiez les champs et le format du portrait."
                    else "Réception non confirmée. Vérifiez auprès des validateurs avant de renvoyer."
            } catch (_: Exception) {
                message.value = "Connexion interrompue. Réception non confirmée. Vérifiez avant de renvoyer."
            } finally { enCours.value = false }
        }
    }
}

class DeclarationFragment : Fragment(R.layout.fragment_declaration) {
    private val modele: DeclarationModele by viewModels()
    private val local = SimpleDateFormat("dd/MM/yyyy à HH:mm", Locale.FRANCE)
    private val photo = registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri == null) return@registerForActivityResult
        val b = FragmentDeclarationBinding.bind(requireView())
        val resolver = requireContext().contentResolver
        viewLifecycleOwner.lifecycleScope.launch {
            b.envoyer.isEnabled = false
            b.photo.isEnabled = false
            modele.portrait = null
            b.apercu.setImageDrawable(null)
            try {
                modele.portrait = withContext(Dispatchers.IO) {
                    resolver.openInputStream(uri)!!.use { flux ->
                        val tampon = ByteArray(MAX_PHOTO + 1)
                        var taille = 0
                        while (taille <= MAX_PHOTO) {
                            val lu = flux.read(tampon, taille, tampon.size - taille)
                            if (lu <= 0) break
                            taille += lu
                        }
                        require(taille in 1..MAX_PHOTO)
                        val options = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                        BitmapFactory.decodeByteArray(tampon, 0, taille, options)
                        require(options.outMimeType in listOf("image/jpeg", "image/png"))
                        require(options.outWidth.toLong() * options.outHeight in 1L..50_000_000L)
                        tampon.copyOf(taille)
                    }
                }
                apercu(b)
                modele.message.value = "Portrait sélectionné."
            } catch (e: CancellationException) { throw e }
            catch (_: Exception) { modele.message.value = getString(R.string.disparition_portrait_illisible) }
            finally {
                b.envoyer.isEnabled = true
                b.photo.isEnabled = true
            }
        }
    }

    private suspend fun apercu(b: FragmentDeclarationBinding) {
        val octets = modele.portrait ?: return
        val image = withContext(Dispatchers.Default) {
            BitmapFactory.decodeByteArray(octets, 0, octets.size, BitmapFactory.Options().apply { inSampleSize = 8 })
        }
        if (octets === modele.portrait) b.apercu.setImageBitmap(image)
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        val b = FragmentDeclarationBinding.bind(view)
        androidx.core.view.ViewCompat.setOnApplyWindowInsetsListener(view) { v, insets ->
            val bord = insets.getInsets(androidx.core.view.WindowInsetsCompat.Type.systemBars() or
                androidx.core.view.WindowInsetsCompat.Type.ime())
            v.setPadding(0, 0, 0, bord.bottom)
            insets
        }
        val api = DisparitionsApi.ouvrir(requireContext())
        val nav = findNavController()
        b.retour.setOnClickListener { nav.popBackStack() }
        b.photo.setOnClickListener { photo.launch(arrayOf("image/jpeg", "image/png")) }
        viewLifecycleOwner.lifecycleScope.launch { apercu(b) }
        modele.ville?.let { b.villeSignalement.text = "Ville · " + it.nom }
        modele.date?.let { b.dateDisparition.text = getString(R.string.disparition_date, local.format(it)) }
        b.villeSignalement.setOnClickListener {
            viewLifecycleOwner.lifecycleScope.launch {
                b.villeSignalement.isEnabled = false
                try {
                    val villes = api.villes().data
                    if (villes.isEmpty()) modele.message.value = "Aucune ville disponible."
                    else MaterialAlertDialogBuilder(requireContext()).setTitle("Ville de disparition")
                        .setItems(villes.map { it.nom }.toTypedArray()) { _, i ->
                            modele.ville = villes[i]
                            b.villeSignalement.text = "Ville · " + villes[i].nom
                        }.show()
                } catch (e: CancellationException) { throw e }
                catch (_: Exception) { modele.message.value = "Impossible de charger les villes. Réessayez." }
                finally { b.villeSignalement.isEnabled = true }
            }
        }
        b.dateDisparition.setOnClickListener {
            val c = Calendar.getInstance().apply { modele.date?.let { time = it } }
            DatePickerDialog(requireContext(), { _, an, mois, jour ->
                TimePickerDialog(requireContext(), { _, heure, minute ->
                    c.clear()
                    c.set(an, mois, jour, heure, minute)
                    modele.date = c.time
                    b.dateDisparition.text = getString(R.string.disparition_date, local.format(c.time))
                }, c.get(Calendar.HOUR_OF_DAY), c.get(Calendar.MINUTE), true).show()
            }, c.get(Calendar.YEAR), c.get(Calendar.MONTH), c.get(Calendar.DAY_OF_MONTH)).apply {
                datePicker.maxDate = System.currentTimeMillis()
            }.show()
        }
        modele.message.observe(viewLifecycleOwner) { b.statutEnvoi.text = it }
        val retour = requireActivity().onBackPressedDispatcher.addCallback(viewLifecycleOwner, false) {
            modele.message.value = "Envoi en cours. Patientez jusqu’à la confirmation."
        }
        modele.enCours.observe(viewLifecycleOwner) { actif ->
            retour.isEnabled = actif
            listOf(b.envoyer, b.retour, b.photo, b.dateDisparition, b.villeSignalement, b.age,
                b.prenom, b.dernierLieu, b.signalement, b.telephoneFamille).forEach { it.isEnabled = !actif }
        }
        modele.resultat.observe(viewLifecycleOwner) {
            nav.previousBackStackEntry?.savedStateHandle?.set("depot", it)
            nav.popBackStack()
        }
        b.envoyer.setOnClickListener {
            val ville = modele.ville
            val date = modele.date
            val age = b.age.text.toString().toIntOrNull()
            val tel = b.telephoneFamille.text.toString().trim()
            val portrait = modele.portrait
            val erreur = when {
                ville == null -> "Choisissez la ville de disparition."
                b.prenom.text.isNullOrBlank() -> "Indiquez le prénom."
                age == null || age < 0 -> "Indiquez l’âge à la disparition."
                b.dernierLieu.text.isNullOrBlank() -> "Indiquez le dernier lieu connu."
                date == null || date.after(Date()) -> "Choisissez une date et une heure dans le passé."
                b.signalement.text.isNullOrBlank() -> "Décrivez la personne."
                !tel.matches(Regex("[+]?[0-9]{9,15}")) -> "Le numéro doit comporter 9 à 15 chiffres."
                portrait == null -> "Ajoutez un portrait."
                else -> null
            }
            if (erreur != null) {
                modele.message.value = erreur
                return@setOnClickListener
            }
            val champs = mapOf("ville_id" to ville!!.id, "prenom" to b.prenom.text.toString().trim(),
                "age" to age.toString(), "dernier_lieu" to b.dernierLieu.text.toString().trim(),
                "signalement" to b.signalement.text.toString().trim(), "telephone_famille" to tel,
                "disparition_at" to SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ssXXX", Locale.US).format(date!!))
            val effet = if (age!! < 18) "La fiche du mineur sera visible immédiatement, avec la mention non vérifiée."
                else "La fiche attendra la validation avant diffusion."
            val titre = if (age < 18) R.string.disparition_envoi_mineur else R.string.disparition_envoi_adulte
            MaterialAlertDialogBuilder(requireContext()).setTitle(getString(titre, ville.nom))
                .setMessage("${champs["prenom"]}, ${ageAffiche(age)} · ${local.format(date)}\n${effet}")
                .setNegativeButton("Corriger", null).setPositiveButton("Envoyer") { _, _ ->
                    modele.envoyer(api, formulaire(champs, portrait!!))
                }.show()
        }
    }
}
