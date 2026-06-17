package com.lushi.citoyenne.ui.proches

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.core.content.ContextCompat
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import com.lushi.citoyenne.data.model.Proche
import com.lushi.citoyenne.databinding.ItemProcheBinding
import com.lushi.citoyenne.ui.common.StatutProcheUi

/** Liste des proches du citoyen (écran Proches). */
class ProcheAdapter(
    private val onRetirer: (Proche) -> Unit
) : ListAdapter<Proche, ProcheAdapter.VH>(DIFF) {

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): VH {
        val binding = ItemProcheBinding.inflate(
            LayoutInflater.from(parent.context), parent, false
        )
        return VH(binding)
    }

    override fun onBindViewHolder(holder: VH, position: Int) {
        holder.bind(getItem(position))
    }

    inner class VH(private val binding: ItemProcheBinding) :
        RecyclerView.ViewHolder(binding.root) {

        fun bind(proche: Proche) {
            val ctx = binding.root.context
            binding.tvNom.text = "${proche.prenom} ${proche.nom}".trim()
            binding.tvInitiales.text = initiales(proche.prenom, proche.nom)

            // Téléphone seulement s'il est connu (utile en urgence) ; sinon ligne masquée.
            val tel = proche.telephone?.trim().orEmpty()
            binding.tvTelephone.text = tel
            binding.tvTelephone.visibility = if (tel.isEmpty()) View.GONE else View.VISIBLE

            // Pastille uniquement pour une invitation encore en attente. Un proche déjà
            // accepté n'a pas besoin de libellé « actif » (il est sous « Mes proches »).
            if (proche.statut_invitation == "invite") {
                binding.tvStatut.visibility = View.VISIBLE
                binding.tvStatut.setText(StatutProcheUi.libelle(proche.statut_invitation))
                binding.tvStatut.setTextColor(
                    ContextCompat.getColor(ctx, StatutProcheUi.couleur(proche.statut_invitation))
                )
                binding.tvStatut.backgroundTintList = ContextCompat.getColorStateList(
                    ctx, StatutProcheUi.couleurFond(proche.statut_invitation)
                )
            } else {
                binding.tvStatut.visibility = View.GONE
            }

            binding.btnRetirer.setOnClickListener { onRetirer(proche) }
        }

        private fun initiales(prenom: String, nom: String): String {
            val p = prenom.trim().firstOrNull()?.uppercase() ?: ""
            val n = nom.trim().firstOrNull()?.uppercase() ?: ""
            return (p + n).ifBlank { "?" }
        }
    }

    companion object {
        private val DIFF = object : DiffUtil.ItemCallback<Proche>() {
            override fun areItemsTheSame(a: Proche, b: Proche) = a.id == b.id
            override fun areContentsTheSame(a: Proche, b: Proche) = a == b
        }
    }
}