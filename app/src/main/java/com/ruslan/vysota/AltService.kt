package com.ruslan.vysota

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.location.altitude.AltitudeConverter
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import java.util.concurrent.Executors
import kotlin.math.pow

/**
 * Фоновая служба: берёт высоту с GPS, сглаживает барометром,
 * обновляет виджет и уведомление.
 */
class AltService : Service(), SensorEventListener, LocationListener {

    private lateinit var lm: LocationManager
    private lateinit var sm: SensorManager
    private val main = Handler(Looper.getMainLooper())
    private val exec = Executors.newSingleThreadExecutor()

    private var pressure: Float? = null   // давление с датчика, гПа
    private var gpsAlt: Double? = null    // высота над морем с GPS
    private var offset: Double? = null    // поправка барометра по GPS
    private var lastPush = 0L

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        lm = getSystemService(Context.LOCATION_SERVICE) as LocationManager
        sm = getSystemService(Context.SENSOR_SERVICE) as SensorManager

        val nm = getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(
            NotificationChannel(CHANNEL, "Высота", NotificationManager.IMPORTANCE_LOW).apply {
                setShowBadge(false)
            }
        )
        val n = notif("…")
        if (Build.VERSION.SDK_INT >= 29) {
            startForeground(NOTIF_ID, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION)
        } else {
            startForeground(NOTIF_ID, n)
        }

        sm.getDefaultSensor(Sensor.TYPE_PRESSURE)?.let {
            sm.registerListener(this, it, SensorManager.SENSOR_DELAY_NORMAL)
        }
        try {
            lm.requestLocationUpdates(LocationManager.GPS_PROVIDER, 2000L, 0f, this, Looper.getMainLooper())
        } catch (e: SecurityException) {
            stopSelf()
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int = START_STICKY

    override fun onDestroy() {
        sm.unregisterListener(this)
        try { lm.removeUpdates(this) } catch (_: Exception) {}
        exec.shutdown()
        super.onDestroy()
    }

    // --- Барометр ---
    override fun onSensorChanged(e: SensorEvent) {
        pressure = e.values[0]
        push()
    }

    override fun onAccuracyChanged(s: Sensor?, a: Int) {}

    // --- GPS ---
    override fun onLocationChanged(loc: Location) {
        if (!loc.hasAltitude()) return
        exec.execute {
            var alt = loc.altitude // высота над эллипсоидом
            if (Build.VERSION.SDK_INT >= 34) {
                // Переводим в высоту над уровнем моря
                try {
                    AltitudeConverter().addMslAltitudeToLocation(this, loc)
                    if (loc.hasMslAltitude()) alt = loc.mslAltitudeMeters
                } catch (_: Exception) {}
            }
            main.post { onGps(alt, loc) }
        }
    }

    @Deprecated("Deprecated in Java")
    override fun onStatusChanged(p: String?, s: Int, b: android.os.Bundle?) {}
    override fun onProviderEnabled(p: String) {}
    override fun onProviderDisabled(p: String) {}

    private fun onGps(alt: Double, loc: Location) {
        gpsAlt = alt
        val goodFix = !loc.hasVerticalAccuracy() || loc.verticalAccuracyMeters < 20f
        val p = pressure
        if (p != null && goodFix) {
            val diff = alt - baroStd(p)
            offset = offset?.let { it * 0.9 + diff * 0.1 } ?: diff
        }
        push(force = offset == null)
    }

    private fun baroStd(p: Float): Double =
        SensorManager.getAltitude(SensorManager.PRESSURE_STANDARD_ATMOSPHERE, p).toDouble()

    private fun currentAlt(): Double? {
        val p = pressure
        val o = offset
        return if (p != null && o != null) baroStd(p) + o else gpsAlt
    }

    /** Давление, приведённое к уровню моря (как в прогнозе погоды). */
    private fun seaLevelPressure(alt: Double?): Double? {
        val p = pressure ?: return null
        if (alt == null) return p.toDouble()
        return p / (1.0 - alt / 44330.0).pow(5.255)
    }

    private fun push(force: Boolean = false) {
        val now = System.currentTimeMillis()
        if (!force && now - lastPush < 3000) return
        lastPush = now

        val alt = currentAlt()
        val slp = seaLevelPressure(alt)
        Store.save(this, alt, slp)
        AltWidget.updateAll(this)

        val text = buildString {
            append(alt?.let { "${Math.round(it)} m" } ?: "нет GPS")
            slp?.let { append("  ·  ${Math.round(it)} hPa") }
        }
        getSystemService(NotificationManager::class.java).notify(NOTIF_ID, notif(text))
    }

    private fun notif(text: String): Notification {
        val open = PendingIntent.getActivity(
            this, 0, Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        return Notification.Builder(this, CHANNEL)
            .setSmallIcon(R.drawable.ic_mountain)
            .setContentTitle(text)
            .setContentIntent(open)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setVisibility(Notification.VISIBILITY_PUBLIC)
            .build()
    }

    companion object {
        private const val CHANNEL = "alt"
        private const val NOTIF_ID = 1

        fun start(ctx: Context) {
            try {
                ctx.startForegroundService(Intent(ctx, AltService::class.java))
            } catch (_: Exception) {}
        }

        fun stop(ctx: Context) {
            ctx.stopService(Intent(ctx, AltService::class.java))
        }
    }
}
