package dev.dillieo.wallpaperbuddy.data

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

enum class WallpaperTarget { HOME, LOCK, BOTH }

enum class RotationPool { ALL, FAVORITES }

enum class RotationOrder { SHUFFLE, SEQUENTIAL }

data class RotationSettings(
    val enabled: Boolean,
    val intervalMinutes: Long,
    val target: WallpaperTarget,
    val pool: RotationPool,
    val order: RotationOrder,
    val syncFolderUri: String?,
)

private val Context.dataStore by preferencesDataStore(name = "settings")

class SettingsRepository(private val context: Context) {

    private object Keys {
        val rotationEnabled = booleanPreferencesKey("rotation_enabled")
        val rotationIntervalMinutes = longPreferencesKey("rotation_interval_minutes")
        val rotationTarget = stringPreferencesKey("rotation_target")
        val rotationPool = stringPreferencesKey("rotation_pool")
        val rotationOrder = stringPreferencesKey("rotation_order")
        val syncFolderUri = stringPreferencesKey("sync_folder_uri")
        val shuffleQueue = stringPreferencesKey("shuffle_queue")
        val lastAppliedId = longPreferencesKey("last_applied_id")

        /** System wallpaper ID as of our last successful apply; see [getLastWallpaperId]. */
        val lastWallpaperId = intPreferencesKey("last_wallpaper_id")

        /** When rotation last applied a wallpaper; see [getLastRotationAt]. */
        val lastRotationAt = longPreferencesKey("last_rotation_at")

        val logLevel = stringPreferencesKey("log_level")
    }

    val logLevel: Flow<LogLevel> = context.dataStore.data.map { prefs ->
        prefs[Keys.logLevel]?.let { runCatching { LogLevel.valueOf(it) }.getOrNull() }
            ?: LogLevel.DEFAULT
    }

    suspend fun currentLogLevel(): LogLevel = logLevel.first()

    suspend fun setLogLevel(level: LogLevel) =
        context.dataStore.edit { it[Keys.logLevel] = level.name }

    val rotationSettings: Flow<RotationSettings> = context.dataStore.data.map { prefs ->
        RotationSettings(
            enabled = prefs[Keys.rotationEnabled] ?: false,
            intervalMinutes = prefs[Keys.rotationIntervalMinutes] ?: 60L,
            target = prefs[Keys.rotationTarget]?.let { runCatching { WallpaperTarget.valueOf(it) }.getOrNull() }
                ?: WallpaperTarget.BOTH,
            pool = prefs[Keys.rotationPool]?.let { runCatching { RotationPool.valueOf(it) }.getOrNull() }
                ?: RotationPool.ALL,
            order = prefs[Keys.rotationOrder]?.let { runCatching { RotationOrder.valueOf(it) }.getOrNull() }
                ?: RotationOrder.SHUFFLE,
            syncFolderUri = prefs[Keys.syncFolderUri],
        )
    }

    suspend fun currentRotationSettings(): RotationSettings = rotationSettings.first()

    suspend fun setRotationEnabled(enabled: Boolean) =
        context.dataStore.edit { it[Keys.rotationEnabled] = enabled }

    suspend fun setRotationIntervalMinutes(minutes: Long) =
        context.dataStore.edit { it[Keys.rotationIntervalMinutes] = minutes }

    suspend fun setRotationTarget(target: WallpaperTarget) =
        context.dataStore.edit { it[Keys.rotationTarget] = target.name }

    suspend fun setRotationPool(pool: RotationPool) =
        context.dataStore.edit { it[Keys.rotationPool] = pool.name }

    suspend fun setRotationOrder(order: RotationOrder) =
        context.dataStore.edit { it[Keys.rotationOrder] = order.name }

    suspend fun setSyncFolderUri(uri: String?) = context.dataStore.edit { prefs ->
        if (uri == null) prefs.remove(Keys.syncFolderUri) else prefs[Keys.syncFolderUri] = uri
    }

    suspend fun getShuffleQueue(): String =
        context.dataStore.data.map { it[Keys.shuffleQueue] ?: "" }.first()

    suspend fun setShuffleQueue(encoded: String) =
        context.dataStore.edit { it[Keys.shuffleQueue] = encoded }

    suspend fun getLastAppliedId(): Long? =
        context.dataStore.data.map { it[Keys.lastAppliedId] }.first()

    suspend fun setLastAppliedId(id: Long) =
        context.dataStore.edit { it[Keys.lastAppliedId] = id }

    /**
     * The system wallpaper ID recorded after our last successful apply, or null
     * if we've never applied one. Compared against the live ID at the start of a
     * rotation tick to detect a wallpaper that changed behind the app's back.
     */
    suspend fun getLastWallpaperId(): Int? =
        context.dataStore.data.map { it[Keys.lastWallpaperId] }.first()

    suspend fun setLastWallpaperId(id: Int) =
        context.dataStore.edit { it[Keys.lastWallpaperId] = id }

    /**
     * When rotation last actually applied a wallpaper, or null if it hasn't
     * since this was recorded. The baseline
     * [dev.dillieo.wallpaperbuddy.work.RotationCatchUp] measures against to
     * decide whether the system has skipped a rotation.
     *
     * Wall-clock rather than [android.os.SystemClock.elapsedRealtime] because
     * it is compared across process deaths and reboots, which reset uptime.
     * That makes it sensitive to clock changes, so readers treat a timestamp in
     * the future as no baseline at all.
     */
    suspend fun getLastRotationAt(): Long? =
        context.dataStore.data.map { it[Keys.lastRotationAt] }.first()

    suspend fun setLastRotationAt(millis: Long) =
        context.dataStore.edit { it[Keys.lastRotationAt] = millis }
}
