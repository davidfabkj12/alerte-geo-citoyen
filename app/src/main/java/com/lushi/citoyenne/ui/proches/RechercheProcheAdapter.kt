package com.lushi.citoyenne.ui.proches

import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import com.lushi.citoyenne.R
import com.lushi.citoyenne.data.model.CitoyenRecherche
import com.lushi.citoyenne.databinding.ItemRechercheProcheBinding

/** Résultats de recherche de citoyens à inviter. */
class RechercheProcheAdapter(
    private val onInviter: (CitoyenRecherche) -> Unit
) : ListAdapter<CitoyenRecherche, RechercheProcheAdapter.VH>(DIFF) {

    private var invites: Set<String> = emptySet()

    /** Met à jour la liste des emails déjà invités (bouton désactivé). */
    fun majInvites(nouveau: Set<String>) {
        invites = nouveau
        notifyDataSetChanged()
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): VH {
        val binding = ItemRechercheProcheBinding.inflate(
            LayoutInflater.from(parent.context), parent, false
        )
        return VH(binding)
    }

    override fun onBindViewHolder(holder: VH, position: Int) = holder.bind(getItem(position))

    inner class VH(private val binding: ItemRechercheProcheBinding) :
        RecyclerView.ViewHolder(binding.root) {

        fun bind(c: CitoyenRecherche) {
            binding.tvNom.text = "${c.prenom} ${c.nom}".trim()
            binding.tvContact.text = c.telephone?.takeIf { it.isNotBlank() } ?: c.email
            binding.tvInitiales.text = initiales(c.prenom, c.nom)

            val dejaInvite = c.email in invites
            binding.btnInviter.isEnabled = !dejaInvite
            binding.btnInviter.setText(
                if (dejaInvite) R.string.proches_invite_envoye else R.string.proches_inviter
            )
            binding.btnInviter.setOnClickListener { if (!dejaInvite) onInviter(c) }
        }

        private fun initiales(prenom: String, nom: String): String {
            val p = prenom.trim().firstOrNull()?.uppercase() ?: ""
            val n = nom.trim().firstOrNull()?.uppercase() ?: ""
            return (p + n).ifBlank { "?" }
        }
    }

    companion object {
        private val DIFF = object : DiffUtil.ItemCallback<CitoyenRecherche>() {
            override fun areItemsTheSame(a: CitoyenRecherche, b: CitoyenRecherche) = a.id == b.id
            override fun areContentsTheSame(a: CitoyenRecherche, b: CitoyenRecherche) = a == b
        }
    }
}