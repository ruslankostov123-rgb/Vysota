package com.ruslan.vysota

import android.Manifest
import android.app.Activity
import android.content.pm.PackageManager
import android.graphics.Color
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.widget.ImageView
import android.widget.Toast

/**
 * Экран приложения: чёрный фон и цифры. Больше ничего.
 * Долгое нажатие — остановить службу.
 */
class MainActivity : Activity() {

    private lateinit var img: ImageView
    private val h = Handler(Looper.getMainLooper())
    private val tick = object : Runnable {
        override fun run() {
            img.setImageBitmap(Lcd.render(Store.alt(this@MainActivity), Store.pressure(this@MainActivity), onBlack = true))
            h.postDelayed(this, 1000)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        img = ImageView(this).apply {
            setBackgroundColor(Color.BLACK)
            scaleType = ImageView.ScaleType.FIT_CENTER
            setOnLongClickListener {
                AltService.stop(this@MainActivity)
                Toast.makeText(this@MainActivity, "Остановлено", Toast.LENGTH_SHORT).show()
                true
            }
            setOnClickListener { startIfAllowed() }
        }
        setContentView(img)
        window.statusBarColor = Color.BLACK
        window.navigationBarColor = Color.BLACK

        val need = mutableListOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION)
        if (Build.VERSION.SDK_INT >= 33) need += Manifest.permission.POST_NOTIFICATIONS
        val missing = need.filter { checkSelfPermission(it) != PackageManager.PERMISSION_GRANTED }
        if (missing.isEmpty()) startIfAllowed() else requestPermissions(missing.toTypedArray(), 1)
    }

    override fun onRequestPermissionsResult(code: Int, perms: Array<out String>, res: IntArray) {
        super.onRequestPermissionsResult(code, perms, res)
        startIfAllowed()
    }

    private fun startIfAllowed() {
        if (checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED) {
            AltService.start(this)
        } else {
            Toast.makeText(this, "Нужен доступ к местоположению", Toast.LENGTH_LONG).show()
        }
    }

    override fun onResume() { super.onResume(); h.post(tick) }
    override fun onPause() { h.removeCallbacks(tick); super.onPause() }
}
