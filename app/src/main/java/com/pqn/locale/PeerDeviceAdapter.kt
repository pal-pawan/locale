package com.pqn.locale

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import androidx.recyclerview.widget.RecyclerView

class PeerDeviceAdapter(
    private val onPeerClick: (WifiP2pPeer) -> Unit
) : RecyclerView.Adapter<PeerDeviceAdapter.PeerViewHolder>() {
    private val peers = mutableListOf<WifiP2pPeer>()

    fun submitPeers(newPeers: List<WifiP2pPeer>) {
        peers.clear()
        peers.addAll(newPeers)
        notifyDataSetChanged()
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): PeerViewHolder {
        val view = LayoutInflater.from(parent.context)
            .inflate(R.layout.item_peer_device, parent, false)
        return PeerViewHolder(view)
    }

    override fun getItemCount(): Int = peers.size

    override fun onBindViewHolder(holder: PeerViewHolder, position: Int) {
        holder.bind(peers[position], onPeerClick)
    }

    class PeerViewHolder(itemView: View) : RecyclerView.ViewHolder(itemView) {
        private val nameTextView: TextView = itemView.findViewById(R.id.deviceNameTextView)
        private val addressTextView: TextView = itemView.findViewById(R.id.deviceAddressTextView)

        fun bind(peer: WifiP2pPeer, onPeerClick: (WifiP2pPeer) -> Unit) {
            nameTextView.text = peer.deviceName.ifBlank { "Unknown device" }
            addressTextView.text = peer.deviceAddress
            itemView.setOnClickListener { onPeerClick(peer) }
        }
    }
}
