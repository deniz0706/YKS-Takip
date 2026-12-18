package com.deniz0706.ykstakip.data

/**
 * Prevents a failed legacy JSON read from being mistaken for an empty store.
 *
 * Repositories may still expose an empty fallback to existing read-only callers,
 * but every write path must consult this guard before persisting that fallback.
 * The original SharedPreferences value is deliberately left untouched.
 */
internal class LegacyDataWriteGuard(private val dataLabel: String) {
    @Volatile
    private var blocked = false

    val isBlocked: Boolean
        get() = blocked

    fun markUnreadable() {
        blocked = true
    }

    /** Called only after the persisted source is parsed successfully or explicitly restored. */
    fun markReadable() {
        blocked = false
    }

    fun requireWritable() {
        check(!blocked) {
            "$dataLabel verileri okunamadı. Veri kaybını önlemek için kayıt durduruldu. " +
                "Önce geçerli bir yedekten geri yükleyin."
        }
    }
}
