package com.ruslan.vysota

import android.content.Context

/** Последние значения, чтобы их видели и виджет, и экран приложения. */
object Store {
    private const val PREFS = "vysota"

    fun save(ctx: Context, alt: Double?, pressure: Double?) {
        ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putFloat("alt", alt?.toFloat() ?: Float.NaN)
            .putFloat("p", pressure?.toFloat() ?: Float.NaN)
            .apply()
    }

    fun alt(ctx: Context): Double? = read(ctx, "alt")
    fun pressure(ctx: Context): Double? = read(ctx, "p")

    private fun read(ctx: Context, key: String): Double? {
        val v = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getFloat(key, Float.NaN)
        return if (v.isNaN()) null else v.toDouble()
    }
}
