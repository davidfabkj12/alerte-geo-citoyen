package com.lushi.citoyenne.ui.proches

import android.view.LayoutInflater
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
            binding.tvEmail.text = proche.email

            binding.tvStatut.setText(StatutProcheUi.libelle(proche.statut_invitation))
            binding.tvStatut.setBackgroundColor(
                ContextCompat.getColor(ctx, StatutProcheUi.couleur(proche.statut_invitation))
            )

            binding.btnRetirer.setOnClickListener { onRetirer(proche) }
        }
    }

    companion object {
        private val DIFF = object : DiffUtil.ItemCallback<Proche>() {
            override fun areItemsTheSame(a: Proche, b: Proche) = a.id == b.id
            override fun areContentsTheSame(a: Proche, b: Proche) = a == b
        }
    }
}