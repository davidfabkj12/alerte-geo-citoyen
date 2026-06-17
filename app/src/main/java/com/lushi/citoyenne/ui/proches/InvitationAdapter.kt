package com.lushi.citoyenne.ui.proches

import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import com.lushi.citoyenne.R
import com.lushi.citoyenne.data.model.Invitation
import com.lushi.citoyenne.databinding.ItemInvitationBinding

/** Invitations reçues, avec actions accepter / refuser (écran Proches). */
class InvitationAdapter(
    private val onReponse: (Invitation, String) -> Unit
) : ListAdapter<Invitation, InvitationAdapter.VH>(DIFF) {

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): VH {
        val binding = ItemInvitationBinding.inflate(
            LayoutInflater.from(parent.context), parent, false
        )
        return VH(binding)
    }

    override fun onBindViewHolder(holder: VH, position: Int) {
        holder.bind(getItem(position))
    }

    inner class VH(private val binding: ItemInvitationBinding) :
        RecyclerView.ViewHolder(binding.root) {

        fun bind(invitation: Invitation) {
            val ctx = binding.root.context
            val demandeur = "${invitation.prenom} ${invitation.nom}".trim()
            binding.tvInvitePar.text = ctx.getString(R.string.proches_invite_par, demandeur)
            binding.tvInitiales.text = initiales(invitation.prenom, invitation.nom)

            binding.btnAccepter.setOnClickListener { onReponse(invitation, "accepte") }
            binding.btnRefuser.setOnClickListener { onReponse(invitation, "refuse") }
        }

        private fun initiales(prenom: String, nom: String): String {
            val p = prenom.trim().firstOrNull()?.uppercase() ?: ""
            val n = nom.trim().firstOrNull()?.uppercase() ?: ""
            return (p + n).ifBlank { "?" }
        }
    }

    companion object {
        private val DIFF = object : DiffUtil.ItemCallback<Invitation>() {
            override fun areItemsTheSame(a: Invitation, b: Invitation) = a.id == b.id
            override fun areContentsTheSame(a: Invitation, b: Invitation) = a == b
        }
    }
}