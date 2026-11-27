package com.gentlefit.jigsaw.data.settings

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

enum class BoardBackground(val label: String) {
    LIGHT("Light"),
    NEUTRAL("Neutral"),
    DARK("Dark"),
    HIGH_CONTRAST("High contrast"),
    LINEN("Linen texture"),
    FELT("Felt texture"),
}

data class Settings(
    val background: BoardBackground = BoardBackground.NEUTRAL,
    val soundOn: Boolean = true,
    val vibrationOn: Boolean = true,
    /** Tap a piece, then tap where it goes — no dragging needed. */
    val tapToPlace: Boolean = false,
    val lastPieceCount: Int = 36,
)

private val Context.settingsStore: DataStore<Preferences> by preferencesDataStore(name = "settings")
private val Context.catalogStore: DataStore<Preferences> by preferencesDataStore(name = "catalog_meta")

class SettingsRepository(private val context: Context) {
    private object K {
        val background = stringPreferencesKey("board_background")
        val sound = booleanPreferencesKey("sound_on")
        val vibration = booleanPreferencesKey("vibration_on")
        val tapToPlace = booleanPreferencesKey("tap_to_place")
        val lastPieceCount = intPreferencesKey("last_piece_count")
    }

    val settings: Flow<Settings> = context.settingsStore.data.map { p ->
        Settings(
            background = p[K.background]?.let { runCatching { BoardBackground.valueOf(it) }.getOrNull() }
                ?: BoardBackground.NEUTRAL,
            soundOn = p[K.sound] ?: true,
            vibrationOn = p[K.vibration] ?: true,
            tapToPlace = p[K.tapToPlace] ?: false,
            lastPieceCount = p[K.lastPieceCount] ?: 36,
        )
    }

    suspend fun setBackground(b: BoardBackground) = context.settingsStore.edit { it[K.background] = b.name }
    suspend fun setSound(on: Boolean) = context.settingsStore.edit { it[K.sound] = on }
    suspend fun setVibration(on: Boolean) = context.settingsStore.edit { it[K.vibration] = on }
    suspend fun setTapToPlace(on: Boolean) = context.settingsStore.edit { it[K.tapToPlace] = on }
    suspend fun setLastPieceCount(n: Int) = context.settingsStore.edit { it[K.lastPieceCount] = n }
}

data class CatalogMeta(
    val catalogVersion: String? = null,
    val remoteTotal: Int = 0,
    val lastSuccessAt: Long = 0,
    val lastAttemptAt: Long = 0,
    val lastError: String? = null,
    /** Raw JSON of the last good index, so paging works offline. */
    val indexJson: String? = null,
)

class CatalogMetaStore(private val context: Context) {
    private object K {
        val version = stringPreferencesKey("catalog_version")
        val total = intPreferencesKey("remote_total")
        val success = longPreferencesKey("last_success_at")
        val attempt = longPreferencesKey("last_attempt_at")
        val error = stringPreferencesKey("last_error")
        val index = stringPreferencesKey("index_json")
    }

    val meta: Flow<CatalogMeta> = context.catalogStore.data.map { p ->
        CatalogMeta(p[K.version], p[K.total] ?: 0, p[K.success] ?: 0, p[K.attempt] ?: 0, p[K.error], p[K.index])
    }

    suspend fun recordSuccess(version: String, total: Int, indexJson: String, now: Long) =
        context.catalogStore.edit {
            it[K.version] = version
            it[K.total] = total
            it[K.success] = now
            it[K.attempt] = now
            it[K.index] = indexJson
            it.remove(K.error)
        }

    suspend fun recordFailure(message: String, now: Long) = context.catalogStore.edit {
        it[K.attempt] = now
        it[K.error] = message
    }
}
