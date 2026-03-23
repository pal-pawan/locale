package com.pqn.locale

import android.Manifest
import android.content.Intent
import android.content.IntentFilter
import android.content.ComponentCallbacks2
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.util.Log
import android.net.wifi.p2p.WifiP2pManager
import android.widget.Button
import android.widget.TextView
import androidx.activity.ComponentActivity
import androidx.core.content.ContextCompat
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import java.net.Socket

class MainActivity : ComponentActivity() {
    private lateinit var wifiDirectManager: WifiDirectManager
    private lateinit var wifiDirectReceiver: WifiDirectBroadcastReceiver
    private lateinit var peerDeviceAdapter: PeerDeviceAdapter
    private lateinit var peersRecyclerView: RecyclerView
    private lateinit var roleValueTextView: TextView
    private lateinit var hostIpValueTextView: TextView
    private lateinit var makeVisibleButton: Button
    private var serverThread: ServerThread? = null
    private var clientThread: ClientThread? = null
    private var receiverRegistered = false
    private var currentRole: String = "Unknown"
    private var currentHostIp: String = "N/A"
    private var isP2pConnected: Boolean = false
    private var hasRetriedAfterConnectionLoss: Boolean = false
    private var hasSocketConnectedBefore: Boolean = false

    private val statusListener: (String) -> Unit = { status ->
        if (
            status == "Connection lost" &&
            isP2pConnected &&
            currentRole == "Client" &&
            hasSocketConnectedBefore &&
            !hasRetriedAfterConnectionLoss
        ) {
            hasRetriedAfterConnectionLoss = true
            runOnUiThread {
                startClientThread(currentHostIp)
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)
        ChatSessionManager.setLocalDeviceName(Build.MODEL ?: "device")
        ChatSessionManager.addStatusListener(statusListener)

        peerDeviceAdapter = PeerDeviceAdapter { peer ->
            if (!::wifiDirectManager.isInitialized) {
                Log.w(TAG, "Ignoring peer tap: WifiDirectManager not initialized yet")
                return@PeerDeviceAdapter
            }
            wifiDirectManager.connectToDevice(peer.deviceAddress) { success, reason ->
                if (success) {
                    Log.i(TAG, "Connect requested to ${peer.deviceName} (${peer.deviceAddress})")
                } else {
                    Log.e(
                        TAG,
                        "Connect failed for ${peer.deviceName} (${peer.deviceAddress}), reason: $reason"
                    )
                }
            }
        }
        peersRecyclerView = findViewById(R.id.peersRecyclerView)
        peersRecyclerView.layoutManager = LinearLayoutManager(this)
        peersRecyclerView.adapter = peerDeviceAdapter
        roleValueTextView = findViewById(R.id.roleValueTextView)
        hostIpValueTextView = findViewById(R.id.hostIpValueTextView)
        makeVisibleButton = findViewById(R.id.makeVisibleButton)

        makeVisibleButton.setOnClickListener {
            if (!::wifiDirectManager.isInitialized) {
                Log.w(TAG, "Cannot make device visible: permissions/setup incomplete")
                return@setOnClickListener
            }
            wifiDirectManager.makeDeviceVisible { success, reason ->
                if (success) {
                    Log.i(TAG, "Visibility enabled: device can be discovered by peers")
                } else {
                    Log.e(TAG, "Visibility enable failed, reason: $reason")
                }
            }
        }

        initializeWifiDirectIfNeeded()
    }

    override fun onResume() {
        super.onResume()
        initializeWifiDirectIfNeeded()
        maybeRegisterReceiverAndStartDiscovery()
    }

    override fun onPause() {
        super.onPause()
        if (receiverRegistered) {
            unregisterReceiver(wifiDirectReceiver)
            receiverRegistered = false
        }
    }

    override fun onDestroy() {
        ChatSessionManager.removeStatusListener(statusListener)
        if (!hasSocketConnectedBefore) {
            stopSocketThreads()
        } else {
            Log.i(TAG, "MainActivity destroyed while chat is active; keeping socket session alive")
        }
        super.onDestroy()
    }

    override fun onTrimMemory(level: Int) {
        super.onTrimMemory(level)
        if (level >= ComponentCallbacks2.TRIM_MEMORY_UI_HIDDEN) {
            if (!hasSocketConnectedBefore) {
                Log.i(TAG, "App moved to background. Closing sockets")
                stopSocketThreads()
            } else {
                Log.i(TAG, "App moved to background with active chat; socket remains open")
            }
        }
    }

    private fun manageSocketThreads(isConnected: Boolean, role: String, hostIp: String) {
        if (!isConnected) {
            if (hasSocketConnectedBefore) {
                Log.w(TAG, "Skipping socket teardown due to active chat socket")
                return
            }
            stopSocketThreads()
            return
        }

        if (hasSocketConnectedBefore && ChatSessionManager.getStatus() == "Connected") {
            return
        }

        when (role) {
            "Host" -> {
                stopClientThread()
                if (serverThread?.isAlive != true) {
                    serverThread = ServerThread(
                        onConnected = ::onSocketConnected,
                        onFailure = {
                            ChatSessionManager.setStatus("Connection lost")
                        }
                    ).also { it.start() }
                    Log.i(TAG, "ServerThread started on port 8888")
                    ChatSessionManager.setStatus("Waiting for client...")
                }
            }
            "Client" -> {
                stopServerThread()
                if (hostIp == "N/A") {
                    Log.e(TAG, "Cannot start ClientThread: host IP is unavailable")
                    return
                }
                if (clientThread?.isAlive != true) {
                    startClientThread(hostIp)
                }
            }
            else -> stopSocketThreads()
        }
    }

    private fun stopSocketThreads() {
        stopServerThread()
        stopClientThread()
        hasSocketConnectedBefore = false
        hasRetriedAfterConnectionLoss = false
        ChatSessionManager.close()
    }

    private fun stopServerThread() {
        serverThread?.closeThread()
        serverThread = null
    }

    private fun stopClientThread() {
        clientThread?.closeThread()
        clientThread = null
    }

    private fun startClientThread(hostIp: String) {
        ChatSessionManager.setStatus("Connecting...")
        clientThread = ClientThread(
            hostIp = hostIp,
            onConnected = ::onSocketConnected,
            onReconnecting = { attempt, max ->
                val state = "Reconnecting... ($attempt/$max)"
                Log.i(TAG, state)
                ChatSessionManager.setStatus(state)
            },
            onFailure = { reason ->
                Log.e(TAG, reason)
                ChatSessionManager.setStatus("Connection lost")
            }
        ).also { it.start() }
        Log.i(TAG, "ClientThread started for host $hostIp:8888")
    }

    private fun onSocketConnected(socket: Socket) {
        Log.i(TAG, "Socket connected. Opening chat")
        ChatSessionManager.attachSocket(socket)
        hasSocketConnectedBefore = true
        hasRetriedAfterConnectionLoss = false
        runOnUiThread {
            startActivity(Intent(this, ChatActivity::class.java))
        }
    }

    companion object {
        private const val TAG = "MainActivity"
    }

    private fun initializeWifiDirectIfNeeded() {
        if (::wifiDirectManager.isInitialized) {
            return
        }
        if (!areRequiredRuntimePermissionsGranted()) {
            Log.w(TAG, "Required runtime permissions are missing. WifiDirect setup is skipped.")
            return
        }

        wifiDirectManager = WifiDirectManager(this)
        Log.i(TAG, "WifiDirectManager initialized")
        wifiDirectReceiver = WifiDirectBroadcastReceiver(
            wifiDirectManager = wifiDirectManager,
            onPeersAvailable = { peers ->
                peerDeviceAdapter.submitPeers(peers)
                Log.i(TAG, "RecyclerView updated with ${peers.size} peer(s)")
            },
            onConnectionState = { isConnected, role, hostIp ->
                val status = if (isConnected) "Connected" else "Disconnected"
                Log.i(TAG, "Connection status: $status, role: $role, hostIp: $hostIp")
                roleValueTextView.text = role
                hostIpValueTextView.text = hostIp
                isP2pConnected = isConnected
                currentRole = role
                currentHostIp = hostIp
                if (isConnected) {
                    hasRetriedAfterConnectionLoss = false
                } else {
                    if (!hasSocketConnectedBefore) {
                        ChatSessionManager.setStatus("Disconnected")
                    } else {
                        Log.w(TAG, "P2P reported disconnected, keeping active socket session alive")
                    }
                }
                manageSocketThreads(isConnected, role, hostIp)
            }
        )
    }

    private fun maybeRegisterReceiverAndStartDiscovery() {
        if (!::wifiDirectManager.isInitialized || !::wifiDirectReceiver.isInitialized || receiverRegistered) {
            if (::wifiDirectManager.isInitialized && !receiverRegistered) {
                wifiDirectManager.startDiscovery()
            }
            return
        }

        val intentFilter = IntentFilter().apply {
            addAction(WifiP2pManager.WIFI_P2P_PEERS_CHANGED_ACTION)
            addAction(WifiP2pManager.WIFI_P2P_CONNECTION_CHANGED_ACTION)
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            registerReceiver(wifiDirectReceiver, intentFilter, RECEIVER_NOT_EXPORTED)
        } else {
            @Suppress("DEPRECATION")
            registerReceiver(wifiDirectReceiver, intentFilter)
        }
        receiverRegistered = true
        wifiDirectManager.startDiscovery()
    }

    private fun areRequiredRuntimePermissionsGranted(): Boolean {
        return requiredRuntimePermissions().all { permission ->
            ContextCompat.checkSelfPermission(this, permission) == PackageManager.PERMISSION_GRANTED
        }
    }

    private fun requiredRuntimePermissions(): List<String> {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            listOf(Manifest.permission.NEARBY_WIFI_DEVICES)
        } else {
            listOf(Manifest.permission.ACCESS_FINE_LOCATION)
        }
    }
}
