package com.lushi.citoyenne.ui.profil

import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.core.content.ContextCompat
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import com.lushi.citoyenne.R
import com.lushi.citoyenne.data.model.AlerteHistorique
import com.lushi.citoyenne.databinding.ItemAlerteHistoriqueBinding
import com.lushi.citoyenne.ui.common.StatutAlerteUi
import com.lushi.citoyenne.util.DateUtils

/** Liste des alertes passées du citoyen (écran Profil). */
class AlerteHistoriqueAdapter :
    ListAdapter<AlerteHistorique, AlerteHistoriqueAdapter.VH>(DIFF) {

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): VH {
        val binding = ItemAlerteHistoriqueBinding.inflate(
            LayoutInflater.from(parent.context), parent, false
        )
        return VH(binding)
    }

    override fun onBindViewHolder(holder: VH, position: Int) {
        holder.bind(getItem(position))
    }

    class VH(private val binding: ItemAlerteHistoriqueBinding) :
        RecyclerView.ViewHolder(binding.root) {

        fun bind(alerte: AlerteHistorique) {
            val ctx = binding.root.context

            binding.tvType.setText(libelleType(alerte.type_incident))

            binding.tvStatut.setText(StatutAlerteUi.libelle(alerte.statut))
            binding.tvStatut.setTextColor(
                ContextCompat.getColor(ctx, StatutAlerteUi.couleur(alerte.statut))
            )
            binding.tvStatut.backgroundTintList = ContextCompat.getColorStateList(
                ctx, StatutAlerteUi.couleurFond(alerte.statut)
            )

            binding.tvDate.text = DateUtils.formaterDateIso(alerte.created_at)

            val description = alerte.description?.trim().orEmpty()
            if (description.isNotEmpty()) {
                binding.tvDescription.text = description
                binding.tvDescription.visibility = android.view.View.VISIBLE
            } else {
                binding.tvDescription.visibility = android.view.View.GONE
            }
        }

        private fun libelleType(type: String): Int = when (type) {
            "medical"  -> R.string.incident_medical
            "securite" -> R.string.incident_securite
            "incendie" -> R.string.incident_incendie
            "accident" -> R.string.incident_accident
            else       -> R.string.incident_autre
        }
    }

    companion object {
        private val DIFF = object : DiffUtil.ItemCallback<AlerteHistorique>() {
            override fun areItemsTheSame(a: AlerteHistorique, b: AlerteHistorique) = a.id == b.id
            override fun areContentsTheSame(a: AlerteHistorique, b: AlerteHistorique) = a == b
        }
    }
}
