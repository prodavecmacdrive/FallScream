package com.example.fallscream

import android.Manifest
import android.app.ActivityManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.widget.SeekBar
import androidx.appcompat.app.AppCompatActivity
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import com.example.fallscream.databinding.ActivityMainBinding

class MainActivity : AppCompatActivity() {

    private lateinit var binding: ActivityMainBinding
    private var isServiceRunning = false

    private val gForceReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            val gForce = intent?.getFloatExtra(FallDetectionService.EXTRA_GFORCE, 0f) ?: 0f
            val isFalling = intent?.getBooleanExtra(FallDetectionService.EXTRA_IS_FALLING, false) ?: false

            binding.tvGForce.text = getString(R.string.current_gforce, gForce)
            binding.tvStatus.text = if (isFalling) getString(R.string.status_falling) else getString(R.string.status_idle)
            binding.tvStatus.setTextColor(if (isFalling) ContextCompat.getColor(this@MainActivity, android.R.color.holo_red_dark)
                                         else ContextCompat.getColor(this@MainActivity, android.R.color.black))
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityMainBinding.inflate(layoutInflater)
        setContentView(binding.root)

        setupUI()
        checkServiceStatus()
    }

    private fun setupUI() {
        binding.btnToggle.setOnClickListener {
            if (isServiceRunning) {
                stopDetectionService()
            } else {
                checkPermissionsAndStart()
            }
        }

        binding.sbSensitivity.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(seekBar: SeekBar?, progress: Int, fromUser: Boolean) {
                val value = 1.0f + (progress / 10f)
                binding.tvSensitivityLabel.text = getString(R.string.sensitivity_label, value)
                if (isServiceRunning) startDetectionService()
            }
            override fun onStartTrackingTouch(seekBar: SeekBar?) {}
            override fun onStopTrackingTouch(seekBar: SeekBar?) {}
        })

        binding.sbDuration.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(seekBar: SeekBar?, progress: Int, fromUser: Boolean) {
                binding.tvDurationLabel.text = getString(R.string.duration_label, progress)
                if (isServiceRunning) startDetectionService()
            }
            override fun onStartTrackingTouch(seekBar: SeekBar?) {}
            override fun onStopTrackingTouch(seekBar: SeekBar?) {}
        })

        // Initial labels
        binding.tvSensitivityLabel.text = getString(R.string.sensitivity_label, 1.0f + (binding.sbSensitivity.progress / 10f))
        binding.tvDurationLabel.text = getString(R.string.duration_label, binding.sbDuration.progress)
    }

    private fun checkServiceStatus() {
        isServiceRunning = isMyServiceRunning(FallDetectionService::class.java)
        updateButtonState()
    }

    private fun isMyServiceRunning(serviceClass: Class<*>): Boolean {
        val manager = getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
        val runningServices = manager.getRunningServices(Int.MAX_VALUE)
        if (runningServices != null) {
            for (service in runningServices) {
                if (serviceClass.name == service.service.className) {
                    return true
                }
            }
        }
        return false
    }

    private fun updateButtonState() {
        binding.btnToggle.text = if (isServiceRunning) getString(R.string.stop_service) else getString(R.string.start_service)
    }

    private fun checkPermissionsAndStart() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            if (ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
                ActivityCompat.requestPermissions(this, arrayOf(Manifest.permission.POST_NOTIFICATIONS), 101)
                return
            }
        }
        startDetectionService()
    }

    private fun startDetectionService() {
        val sensitivity = 1.0f + (binding.sbSensitivity.progress / 10f)
        val duration = binding.sbDuration.progress.toLong()

        val intent = Intent(this, FallDetectionService::class.java).apply {
            putExtra(FallDetectionService.EXTRA_SENSITIVITY, sensitivity)
            putExtra(FallDetectionService.EXTRA_DURATION, duration)
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            startForegroundService(intent)
        } else {
            startService(intent)
        }
        isServiceRunning = true
        updateButtonState()
    }

    private fun stopDetectionService() {
        val intent = Intent(this, FallDetectionService::class.java).apply {
            action = FallDetectionService.ACTION_STOP
        }
        startService(intent)
        isServiceRunning = false
        updateButtonState()
    }

    override fun onResume() {
        super.onResume()
        val filter = IntentFilter(FallDetectionService.BROADCAST_GFORCE)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            registerReceiver(gForceReceiver, filter, Context.RECEIVER_EXPORTED)
        } else {
            registerReceiver(gForceReceiver, filter)
        }
        checkServiceStatus()
    }

    override fun onPause() {
        super.onPause()
        unregisterReceiver(gForceReceiver)
    }

    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, grantResults: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode == 101 && grantResults.isNotEmpty() && grantResults[0] == PackageManager.PERMISSION_GRANTED) {
            startDetectionService()
        }
    }
}
