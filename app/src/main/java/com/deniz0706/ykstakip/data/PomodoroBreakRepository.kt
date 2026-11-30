package com.deniz0706.ykstakip.data

import android.content.Context

/** Persistent, date-scoped break timer and completed-break counter. */
class PomodoroBreakRepository(context: Context) {
    private val prefs = context.applicationContext
        .getSharedPreferences("yks_pomodoro_breaks", Context.MODE_PRIVATE)

    data class Snapshot(
        val durationMinutes: Int,
        val remainingMs: Long,
        val running: Boolean,
        val completedBreaks: Int
    ) {
        val completed: Boolean get() = remainingMs <= 0L
    }

    fun snapshot(date: String): Snapshot {
        val duration = prefs.getInt(durationKey(date), 5).coerceIn(1, 30)
        val stored = prefs.getLong(remainingKey(date), duration * 60_000L)
            .coerceIn(0L, duration * 60_000L)
        val startedAt = prefs.getLong(startKey(date), 0L)
        val running = startedAt > 0L
        val remaining = if (running) {
            (stored - (System.currentTimeMillis() - startedAt).coerceAtLeast(0L)).coerceAtLeast(0L)
        } else stored
        return Snapshot(duration, remaining, running && remaining > 0L,
            prefs.getInt(countKey(date), 0).coerceAtLeast(0))
    }

    fun chooseDuration(date: String, minutes: Int): Snapshot {
        require(minutes == 5 || minutes == 10)
        val state = snapshot(date)
        require(!state.running) { "Mola sayacı çalışırken süre değiştirilemez." }
        prefs.edit().putInt(durationKey(date), minutes)
            .putLong(remainingKey(date), minutes * 60_000L)
            .remove(startKey(date)).apply()
        return snapshot(date)
    }

    fun start(date: String): Snapshot {
        val state = snapshot(date)
        if (!state.running && state.remainingMs > 0L) {
            prefs.edit().putLong(startKey(date), System.currentTimeMillis()).apply()
        }
        return snapshot(date)
    }

    fun pause(date: String): Snapshot {
        val state = snapshot(date)
        prefs.edit().putLong(remainingKey(date), state.remainingMs)
            .remove(startKey(date)).apply()
        return snapshot(date)
    }

    fun reset(date: String): Snapshot {
        val state = snapshot(date)
        prefs.edit().putLong(remainingKey(date), state.durationMinutes * 60_000L)
            .remove(startKey(date)).apply()
        return snapshot(date)
    }

    /** Returns true exactly once when a running break reaches zero. */
    fun finishIfElapsed(date: String): Boolean {
        val state = snapshot(date)
        if (!state.running && !(prefs.getLong(startKey(date), 0L) > 0L && state.remainingMs == 0L)) {
            return false
        }
        if (state.remainingMs > 0L) return false
        prefs.edit()
            .putInt(countKey(date), state.completedBreaks + 1)
            .putLong(remainingKey(date), state.durationMinutes * 60_000L)
            .remove(startKey(date))
            .apply()
        return true
    }

    private fun durationKey(date: String) = "$date:duration"
    private fun remainingKey(date: String) = "$date:remaining"
    private fun startKey(date: String) = "$date:started"
    private fun countKey(date: String) = "$date:completed"
}
