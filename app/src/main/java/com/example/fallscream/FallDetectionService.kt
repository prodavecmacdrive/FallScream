package com.example.fallscream

import android.app.*
import android.content.Context
import android.content.Intent
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.media.AudioAttributes
import android.media.SoundPool
import android.os.Build
import android.os.IBinder
import android.util.Log
import androidx.core.app.NotificationCompat
import kotlin.math.sqrt

class FallDetectionService : Service(), SensorEventListener {

    private lateinit var sensorManager: SensorManager
    private var accelerometer: Sensor? = null

    private lateinit var soundPool: SoundPool
    private var screamSoundId: Int = 0
    private var ouchSoundId: Int = 0

    private var isFalling = false
    private var fallStartTime: Long = 0
    private var lastTriggerTime: Long = 0

    private var impactThreshold = 2.5f    // G
    private var minFallDuration = 200L    // ms
    private val FREE_FALL_THRESHOLD = 0.25f // G
    private val COOLDOWN_MS = 2000L

    companion object {
        const val TAG = "FallDetectionService"
        const val CHANNEL_ID = "FallDetectionChannel"
        const val NOTIFICATION_ID = 1
        const val ACTION_STOP = "STOP_SERVICE"
        const val EXTRA_SENSITIVITY = "EXTRA_SENSITIVITY"
        const val EXTRA_DURATION = "EXTRA_DURATION"
        const val BROADCAST_GFORCE = "BROADCAST_GFORCE"
        const val EXTRA_GFORCE = "EXTRA_GFORCE"
        const val EXTRA_IS_FALLING = "EXTRA_IS_FALLING"
    }

    override fun onCreate() {
        super.onCreate()
        createNotificationChannel()

        val stopIntent = Intent(this, FallDetectionService::class.java).apply {
            action = ACTION_STOP
        }
        val stopPendingIntent = PendingIntent.getService(this, 0, stopIntent, if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) PendingIntent.FLAG_IMMUTABLE else 0)

        val notification = NotificationCompat.Builder(this, CHANNEL_ID)
            .setContentTitle("Fall Detection Active")
            .setContentText("Listening for free fall...")
            .setSmallIcon(android.R.drawable.ic_menu_compass)
            .addAction(android.R.drawable.ic_menu_close_clear_cancel, "Stop", stopPendingIntent)
            .setOngoing(true)
            .build()

        startForeground(NOTIFICATION_ID, notification)

        sensorManager = getSystemService(Context.SENSOR_SERVICE) as SensorManager
        accelerometer = sensorManager.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)
        sensorManager.registerListener(this, accelerometer, SensorManager.SENSOR_DELAY_UI)

        val audioAttributes = AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_ASSISTANCE_SONIFICATION)
            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
            .build()

        soundPool = SoundPool.Builder()
            .setMaxStreams(5)
            .setAudioAttributes(audioAttributes)
            .build()

        screamSoundId = soundPool.load(this, R.raw.scream, 1)
        ouchSoundId = soundPool.load(this, R.raw.ouch, 1)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            stopSelf()
            return START_NOT_STICKY
        }

        impactThreshold = intent?.getFloatExtra(EXTRA_SENSITIVITY, 2.5f) ?: 2.5f
        minFallDuration = intent?.getLongExtra(EXTRA_DURATION, 200L) ?: 200L

        return START_STICKY
    }

    override fun onSensorChanged(event: SensorEvent?) {
        if (event == null) return

        val x = event.values[0]
        val y = event.values[1]
        val z = event.values[2]

        val gForce = sqrt(x * x + y * y + z * z) / SensorManager.GRAVITY_EARTH

        broadcastGForce(gForce)

        val now = System.currentTimeMillis()

        if (now - lastTriggerTime < COOLDOWN_MS) {
            return
        }

        if (gForce < FREE_FALL_THRESHOLD) {
            if (!isFalling) {
                isFalling = true
                fallStartTime = now
            }
        } else {
            if (isFalling) {
                val duration = now - fallStartTime
                if (duration >= minFallDuration && gForce > impactThreshold) {
                    triggerDetection()
                }
                isFalling = false
            }
        }
    }

    private fun broadcastGForce(gForce: Float) {
        val intent = Intent(BROADCAST_GFORCE)
        intent.putExtra(EXTRA_GFORCE, gForce)
        intent.putExtra(EXTRA_IS_FALLING, isFalling)
        sendBroadcast(intent)
    }

    private fun triggerDetection() {
        lastTriggerTime = System.currentTimeMillis()
        playSounds()
    }

    private fun playSounds() {
        soundPool.play(screamSoundId, 1f, 1f, 1, 0, 1f)

        Thread {
            try { Thread.sleep(400) } catch (e: Exception) {}
            soundPool.play(ouchSoundId, 1f, 1f, 1, 0, 1f)
        }.start()
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) {}

    override fun onDestroy() {
        super.onDestroy()
        sensorManager.unregisterListener(this)
        soundPool.release()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val serviceChannel = NotificationChannel(
                CHANNEL_ID,
                "Fall Detection Service Channel",
                NotificationManager.IMPORTANCE_LOW
            )
            val manager = getSystemService(NotificationManager::class.java)
            manager.createNotificationChannel(serviceChannel)
        }
    }
}
