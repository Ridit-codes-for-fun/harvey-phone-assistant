package com.harvey.assistant.ui

import android.Manifest
import android.content.Intent
import android.content.SharedPreferences
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import androidx.appcompat.app.AppCompatActivity
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import com.harvey.assistant.databinding.ActivityMainBinding
import com.harvey.assistant.service.HarveyForegroundService

class MainActivity : AppCompatActivity() {

    private lateinit var binding: ActivityMainBinding
    private lateinit var prefs: SharedPreferences

    private val requiredPermissions = buildList {
        add(Manifest.permission.RECORD_AUDIO)
        add(Manifest.permission.CALL_PHONE)
        add(Manifest.permission.READ_CONTACTS)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            add(Manifest.permission.POST_NOTIFICATIONS)
        }
    }.toTypedArray()

    private val permissionLauncher = registerForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.RequestMultiplePermissions()
    ) { results ->
        if (results.values.all { it }) {
            startListening()
        } else {
            binding.statusText.text = "Harvey needs microphone, call, and contacts permissions to work."
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityMainBinding.inflate(layoutInflater)
        setContentView(binding.root)
        prefs = getSharedPreferences("harvey_prefs", MODE_PRIVATE)

        val listening = prefs.getBoolean("listening_enabled", false)
        binding.listenToggle.isChecked = listening
        updateStatusLabel(listening)

        binding.listenToggle.setOnCheckedChangeListener { _, isChecked ->
            if (isChecked) {
                if (hasAllPermissions()) startListening() else permissionLauncher.launch(requiredPermissions)
            } else {
                stopListening()
            }
            updateStatusLabel(isChecked)
        }

        binding.settingsButton.setOnClickListener {
            startActivity(Intent(this, SettingsActivity::class.java))
        }

        binding.batteryButton.setOnClickListener {
            openBatterySettings()
        }
    }

    private fun hasAllPermissions(): Boolean =
        requiredPermissions.all {
            ContextCompat.checkSelfPermission(this, it) == PackageManager.PERMISSION_GRANTED
        }

    private fun startListening() {
        prefs.edit().putBoolean("listening_enabled", true).apply()
        ContextCompat.startForegroundService(this, Intent(this, HarveyForegroundService::class.java))
    }

    private fun stopListening() {
        prefs.edit().putBoolean("listening_enabled", false).apply()
        stopService(Intent(this, HarveyForegroundService::class.java))
    }

    private fun updateStatusLabel(listening: Boolean) {
        binding.statusText.text = if (listening) {
            "Harvey is listening for its wake word."
        } else {
            "Harvey is off. Flip the switch to start listening."
        }
    }

    private fun openBatterySettings() {
        try {
            val intent = Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS).apply {
                data = Uri.parse("package:$packageName")
            }
            startActivity(intent)
        } catch (e: Exception) {
            startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:$packageName")))
        }
    }
}
