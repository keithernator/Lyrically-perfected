package com.lyrically.player.data

import org.json.JSONArray
import org.json.JSONObject

/** Where a track came from. */
enum class TrackSource { BUNDLED, OFFLINE, ONLINE, LOCAL, YOUTUBE }

/**
 * A playable song. [mediaUri] may be an asset:/// URI (bundled samples),
 * a file:/// URI (saved for offline), a content:// URI (device media) or an
 * https URL (streaming). [webUri] is an optional external link (YouTube/Spotify).
 */
data class Track(
    val id: String,
    val title: String,
    val artist: String,
    val artworkUri: String?,
    val mediaUri: String,
    val durationSec: Int,
    val source: TrackSource,
    /** Stream URL to save locally for offline playback (online tracks). */
    val downloadUri: String? = null,
    /** External page for tracks that play elsewhere (YouTube, Spotify). */
    val webUri: String? = null,
    /** Album name where the source provides one ("" when unknown). */
    val album: String = "",
    /** Embedded lyrics for bundled tracks. */
    val lyrics: String? = null,
) {
    fun toJson(): JSONObject = JSONObject().apply {
        put("id", id)
        put("title", title)
        put("artist", artist)
        put("artwork", artworkUri ?: JSONObject.NULL)
        put("media", mediaUri)
        put("duration", durationSec)
        put("source", source.name)
        put("download", downloadUri ?: JSONObject.NULL)
        put("web", webUri ?: JSONObject.NULL)
        put("lyrics", lyrics ?: JSONObject.NULL)
    }

    companion object {
        fun fromJson(o: JSONObject): Track = Track(
            id = o.getString("id"),
            title = o.optString("title", "Unknown"),
            artist = o.optString("artist", "Unknown artist"),
            artworkUri = o.optString("artwork").ifBlank { null },
            mediaUri = o.optString("media"),
            durationSec = o.optInt("duration", 0),
            source = runCatching { TrackSource.valueOf(o.optString("source", "ONLINE")) }
                .getOrDefault(TrackSource.ONLINE),
            downloadUri = o.optString("download").ifBlank { null },
            webUri = o.optString("web").ifBlank { null },
            lyrics = o.optString("lyrics").ifBlank { null },
        )
    }
}

/** A user playlist: self-contained snapshots so entries survive offline. */
data class Playlist(
    val id: String,
    val name: String,
    val tracks: List<Track>,
    val createdAt: Long,
)

/** One listen-history record. */
data class HistoryEntry(
    val track: Track,
    val playedAt: Long,
)

enum class SortMode(val label: String) {
    FEATURED("Featured"),
    TITLE("Title A–Z"),
    DURATION("Longest first"),
}

fun formatTime(sec: Long): String {
    if (sec <= 0) return "0:00"
    val m = sec / 60
    val s = sec % 60
    return "%d:%02d".format(m, s)
}

fun trackListToJson(list: List<Track>): JSONArray = JSONArray().apply {
    list.forEach { put(it.toJson()) }
}

fun trackListFromJson(arr: JSONArray): List<Track> =
    (0 until arr.length()).map { Track.fromJson(arr.getJSONObject(it)) }
