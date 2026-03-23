package com.pqn.locale

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.net.NetworkInfo
import android.net.wifi.p2p.WifiP2pManager
import android.util.Log
import androidx.core.content.IntentCompat

class WifiDirectBroadcastReceiver(
    private val wifiDirectManager: WifiDirectManager,
    private val onPeersAvailable: (List<WifiP2pPeer>) -> Unit,
    private val onConnectionState: (isConnected: Boolean, role: String, hostIp: String) -> Unit
) : BroadcastReceiver() {

    override fun onReceive(context: Context?, intent: Intent?) {
        when (intent?.action) {
            WifiP2pManager.WIFI_P2P_PEERS_CHANGED_ACTION -> handlePeersChanged()
            WifiP2pManager.WIFI_P2P_CONNECTION_CHANGED_ACTION -> handleConnectionChanged(intent)
        }
    }

    private fun handlePeersChanged() {
        wifiDirectManager.requestPeers { peerList ->
            val peers = peerList.deviceList.map {
                WifiP2pPeer(
                    deviceName = it.deviceName.orEmpty(),
                    deviceAddress = it.deviceAddress.orEmpty()
                )
            }
            Log.i(TAG, "Peers changed. Found ${peers.size} device(s)")
            onPeersAvailable(peers)
        }
    }

    private fun handleConnectionChanged(intent: Intent) {
        val networkInfo = IntentCompat.getParcelableExtra(
            intent,
            WifiP2pManager.EXTRA_NETWORK_INFO,
            NetworkInfo::class.java
        )

        val isConnected = networkInfo?.isConnected == true
        if (!isConnected) {
            Log.i(TAG, "Wi-Fi Direct disconnected")
            onConnectionState(false, "Unknown", "N/A")
            return
        }

        wifiDirectManager.requestConnectionInfo { info ->
            val role = when {
                info.groupFormed && info.isGroupOwner -> "Host"
                info.groupFormed -> "Client"
                else -> "Unknown"
            }
            val hostIp = info.groupOwnerAddress?.hostAddress ?: "N/A"
            Log.i(TAG, "Wi-Fi Direct connected. Role: $role, hostIp: $hostIp")
            onConnectionState(true, role, hostIp)
        }
    }

    companion object {
        private const val TAG = "WifiDirectReceiver"
    }
}

data class WifiP2pPeer(
    val deviceName: String,
    val deviceAddress: String
)
