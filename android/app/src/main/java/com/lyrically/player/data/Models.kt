package com.lyrically.player.data

/** Where a track came from. */
enum class TrackSource { BUNDLED, OFFLINE, ONLINE }

/**
 * A playable song. [mediaUri] may be an asset:/// URI (bundled samples),
 * a file:/// URI (saved for offline) or an https URL (streaming).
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
