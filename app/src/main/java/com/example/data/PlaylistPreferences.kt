package com.example.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.model.AudioTrackItem
import com.example.model.RepeatMode
import com.example.model.TrackSource
import kotlinx.coroutines.flow.first
import org.json.JSONArray
import org.json.JSONObject

private val Context.myPlayerDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "my_player_local_storage"
)

data class StoredPlaylistState(
    val orderedIds: List<String>,
    val localTracks: List<AudioTrackItem>,
    val lastTrackId: String?,
    val isShuffleOn: Boolean,
    val repeatMode: RepeatMode,
)

/**
 * Local device persistence for MY Player (Android equivalent of localStorage).
 * Saves playlist order, user-imported local track metadata, and playback preferences.
 */
class PlaylistPreferences(private val context: Context) {

    private object Keys {
        val TRACK_ORDER_JSON = stringPreferencesKey("track_order_json")
        val LOCAL_TRACKS_JSON = stringPreferencesKey("local_tracks_json")
        val LAST_TRACK_ID = stringPreferencesKey("last_track_id")
        val SHUFFLE_ON = booleanPreferencesKey("shuffle_on")
        val REPEAT_MODE = stringPreferencesKey("repeat_mode")
    }

    suspend fun loadState(): StoredPlaylistState {
        val prefs = context.myPlayerDataStore.data.first()
        val orderedIds = parseIdArray(prefs[Keys.TRACK_ORDER_JSON])
        val localTracks = parseLocalTracks(prefs[Keys.LOCAL_TRACKS_JSON])
        val lastTrackId = prefs[Keys.LAST_TRACK_ID]
        val isShuffleOn = prefs[Keys.SHUFFLE_ON] ?: false
        val repeatMode = prefs[Keys.REPEAT_MODE]
            ?.let { raw -> RepeatMode.entries.firstOrNull { it.name == raw } }
            ?: RepeatMode.ALL

        return StoredPlaylistState(
            orderedIds = orderedIds,
            localTracks = localTracks,
            lastTrackId = lastTrackId,
            isShuffleOn = isShuffleOn,
            repeatMode = repeatMode,
        )
    }

    suspend fun saveOrder(orderedIds: List<String>) {
        val array = JSONArray()
        orderedIds.forEach { array.put(it) }
        context.myPlayerDataStore.edit { prefs ->
            prefs[Keys.TRACK_ORDER_JSON] = array.toString()
        }
    }

    suspend fun savePlaylist(tracks: List<AudioTrackItem>) {
        val idArray = JSONArray()
        val localArray = JSONArray()
        tracks.forEach { track ->
            idArray.put(track.id)
            if (track.isLocal && !track.localUri.isNullOrBlank()) {
                localArray.put(
                    JSONObject().apply {
                        put("id", track.id)
                        put("title", track.title)
                        put("artist", track.artist)
                        put("uri", track.localUri)
                        put("durationMs", track.durationMs)
                    }
                )
            }
        }
        context.myPlayerDataStore.edit { prefs ->
            prefs[Keys.TRACK_ORDER_JSON] = idArray.toString()
            prefs[Keys.LOCAL_TRACKS_JSON] = localArray.toString()
        }
    }

    suspend fun saveLastTrackId(trackId: String) {
        context.myPlayerDataStore.edit { prefs ->
            prefs[Keys.LAST_TRACK_ID] = trackId
        }
    }

    suspend fun saveShuffle(enabled: Boolean) {
        context.myPlayerDataStore.edit { prefs ->
            prefs[Keys.SHUFFLE_ON] = enabled
        }
    }

    suspend fun saveRepeatMode(mode: RepeatMode) {
        context.myPlayerDataStore.edit { prefs ->
            prefs[Keys.REPEAT_MODE] = mode.name
        }
    }

    private fun parseIdArray(raw: String?): List<String> {
        if (raw.isNullOrBlank()) return emptyList()
        return runCatching {
            val array = JSONArray(raw)
            buildList(array.length()) {
                for (i in 0 until array.length()) {
                    val value = array.optString(i)
                    if (value.isNotBlank()) add(value)
                }
            }
        }.getOrDefault(emptyList())
    }

    private fun parseLocalTracks(raw: String?): List<AudioTrackItem> {
        if (raw.isNullOrBlank()) return emptyList()
        return runCatching {
            val array = JSONArray(raw)
            buildList(array.length()) {
                for (i in 0 until array.length()) {
                    val obj = array.optJSONObject(i) ?: continue
                    val id = obj.optString("id")
                    val uri = obj.optString("uri")
                    if (id.isBlank() || uri.isBlank()) continue
                    add(
                        AudioTrackItem(
                            id = id,
                            title = obj.optString("title").ifBlank { "Local Audio" },
                            artist = obj.optString("artist").ifBlank { "Local Audio" },
                            durationMs = obj.optLong("durationMs", 1_000L).coerceAtLeast(1_000L),
                            source = TrackSource.LOCAL,
                            localUri = uri,
                        )
                    )
                }
            }
        }.getOrDefault(emptyList())
    }
}
