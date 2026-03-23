package com.pqn.locale

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.net.wifi.p2p.WifiP2pConfig
import android.net.wifi.p2p.WifiP2pManager
import android.util.Log
import androidx.core.content.ContextCompat

class WifiDirectManager(private val context: Context) {
    private var wifiP2pManager: WifiP2pManager? = null
    private var channel: WifiP2pManager.Channel? = null

    init {
        initialize()
    }

    private fun initialize() {
        if (!hasPermission(Manifest.permission.ACCESS_WIFI_STATE)) {
            Log.e(TAG, "Missing ACCESS_WIFI_STATE permission. Skipping WifiP2p initialization.")
            return
        }

        wifiP2pManager = context.getSystemService(Context.WIFI_P2P_SERVICE) as? WifiP2pManager
        if (wifiP2pManager == null) {
            Log.e(TAG, "WifiP2pManager initialization failed: manager is null")
            return
        }

        try {
            channel = wifiP2pManager?.initialize(context, context.mainLooper) {
                Log.e(TAG, "WifiP2p channel disconnected")
            }
        } catch (securityException: SecurityException) {
            Log.e(TAG, "WifiP2pManager initialization failed due to missing permission", securityException)
            channel = null
            return
        }

        if (channel == null) {
            Log.e(TAG, "WifiP2pManager channel setup failed: channel is null")
        } else {
            Log.i(TAG, "WifiP2pManager and channel initialized successfully")
        }
    }

    fun startDiscovery() {
        val manager = wifiP2pManager
        val activeChannel = channel

        if (manager == null || activeChannel == null) {
            Log.e(TAG, "Cannot start discovery: WifiP2pManager or Channel not initialized")
            return
        }

        try {
            manager.discoverPeers(activeChannel, object : WifiP2pManager.ActionListener {
                override fun onSuccess() {
                    Log.i(TAG, "Peer discovery started")
                }

                override fun onFailure(reason: Int) {
                    Log.e(TAG, "Peer discovery failed with reason code: $reason")
                }
            })
        } catch (securityException: SecurityException) {
            Log.e(TAG, "Peer discovery blocked due to missing permission", securityException)
        }
    }

    fun requestPeers(peerListListener: WifiP2pManager.PeerListListener) {
        val manager = wifiP2pManager
        val activeChannel = channel

        if (manager == null || activeChannel == null) {
            Log.e(TAG, "Cannot request peers: WifiP2pManager or Channel not initialized")
            return
        }

        try {
            manager.requestPeers(activeChannel, peerListListener)
        } catch (securityException: SecurityException) {
            Log.e(TAG, "Peer request blocked due to missing permission", securityException)
        }
    }

    fun connectToDevice(
        deviceAddress: String,
        onResult: (success: Boolean, reason: Int?) -> Unit
    ) {
        val manager = wifiP2pManager
        val activeChannel = channel

        if (manager == null || activeChannel == null) {
            Log.e(TAG, "Cannot connect: WifiP2pManager or Channel not initialized")
            onResult(false, null)
            return
        }

        val config = WifiP2pConfig().apply {
            this.deviceAddress = deviceAddress
        }

        try {
            manager.connect(activeChannel, config, object : WifiP2pManager.ActionListener {
                override fun onSuccess() {
                    Log.i(TAG, "Connection request sent for $deviceAddress")
                    onResult(true, null)
                }

                override fun onFailure(reason: Int) {
                    Log.e(TAG, "Connection request failed for $deviceAddress, reason: $reason")
                    onResult(false, reason)
                }
            })
        } catch (securityException: SecurityException) {
            Log.e(TAG, "Connection blocked due to missing permission", securityException)
            onResult(false, null)
        }
    }

    fun requestConnectionInfo(connectionInfoListener: WifiP2pManager.ConnectionInfoListener) {
        val manager = wifiP2pManager
        val activeChannel = channel

        if (manager == null || activeChannel == null) {
            Log.e(TAG, "Cannot request connection info: manager/channel not initialized")
            return
        }

        try {
            manager.requestConnectionInfo(activeChannel, connectionInfoListener)
        } catch (securityException: SecurityException) {
            Log.e(TAG, "Connection info request blocked due to missing permission", securityException)
        }
    }

    fun makeDeviceVisible(onResult: (success: Boolean, reason: Int?) -> Unit) {
        val manager = wifiP2pManager
        val activeChannel = channel

        if (manager == null || activeChannel == null) {
            Log.e(TAG, "Cannot make device visible: manager/channel not initialized")
            onResult(false, null)
            return
        }

        try {
            manager.createGroup(activeChannel, object : WifiP2pManager.ActionListener {
                override fun onSuccess() {
                    Log.i(TAG, "Device is now visible to peers (group created)")
                    onResult(true, null)
                }

                override fun onFailure(reason: Int) {
                    Log.e(TAG, "Failed to make device visible, reason: $reason")
                    onResult(false, reason)
                }
            })
        } catch (securityException: SecurityException) {
            Log.e(TAG, "Create group blocked due to missing permission", securityException)
            onResult(false, null)
        }
    }

    companion object {
        private const val TAG = "WifiDirectManager"
    }

    private fun hasPermission(permission: String): Boolean {
        return ContextCompat.checkSelfPermission(context, permission) == PackageManager.PERMISSION_GRANTED
    }
}
