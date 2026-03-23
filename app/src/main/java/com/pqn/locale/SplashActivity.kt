package com.pqn.locale

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.util.Log
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat

class SplashActivity : ComponentActivity() {
    private val handler = Handler(Looper.getMainLooper())
    private val navigateToMain = Runnable {
        startActivity(Intent(this, MainActivity::class.java))
        finish()
    }
    private val permissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { grants ->
        val denied = grants.any { !it.value }
        if (denied) {
            Log.e(TAG, "Required permissions denied on splash")
            Toast.makeText(
                this,
                "Permissions denied. Some features may not work properly.",
                Toast.LENGTH_LONG
            ).show()
        }
        scheduleNavigation()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_splash)
        requestRelevantPermissions()
    }

    override fun onDestroy() {
        handler.removeCallbacks(navigateToMain)
        super.onDestroy()
    }

    private fun requestRelevantPermissions() {
        val requiredPermissions = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            arrayOf(Manifest.permission.NEARBY_WIFI_DEVICES)
        } else {
            arrayOf(Manifest.permission.ACCESS_FINE_LOCATION)
        }

        val missingPermissions = requiredPermissions.filterNot { permission ->
            ContextCompat.checkSelfPermission(this, permission) == PackageManager.PERMISSION_GRANTED
        }

        if (missingPermissions.isEmpty()) {
            scheduleNavigation()
            return
        }

        permissionLauncher.launch(missingPermissions.toTypedArray())
    }

    private fun scheduleNavigation() {
        handler.postDelayed(navigateToMain, SPLASH_DURATION_MS)
    }

    companion object {
        private const val TAG = "SplashActivity"
        private const val SPLASH_DURATION_MS = 1500L
    }
}
