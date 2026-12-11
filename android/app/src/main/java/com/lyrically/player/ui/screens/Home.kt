package com.lyrically.player.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.lyrically.player.data.SearchRepository
import com.lyrically.player.data.Track
import com.lyrically.player.ui.AppIcons
import com.lyrically.player.ui.Artwork
import com.lyrically.player.ui.CoverCard
import com.lyrically.player.ui.MoodChip
import com.lyrically.player.ui.revealOnEnter
import androidx.compose.material3.Icon

private val MOODS = listOf(
    "Relax" to "chill relaxing beats",
    "Commute" to "commute driving music",
    "Sleep" to "sleep ambient calm",
    "Energize" to "energize workout hype",
    "Focus" to "focus study lofi",
)

@Composable
fun HomeScreen(
    trending: List<Track>,
    recommendations: List<Track>,
    continueListening: List<Track>,
    libraryTracks: List<Track>,
    currentTrackId: String?,
    isPlaying: Boolean,
    listState: LazyListState,
    onPlayQueue: (List<Track>, Int) -> Unit,
    onSeeAll: (String) -> Unit,
) {
    var mood by remember { mutableStateOf("Relax") }
    var moodResults by remember { mutableStateOf<List<Track>>(emptyList()) }
    var moodLoading by remember { mutableStateOf(false) }
    val context = androidx.compose.ui.platform.LocalContext.current

    LaunchedEffect(mood) {
        val query = MOODS.firstOrNull { it.first == mood }?.second ?: "chill"
        moodLoading = true
        moodResults = try {
            SearchRepository.search(
                context,
                query,
                SearchRepository.Backend.AUDIUS,
            )
        } catch (e: Exception) {
            emptyList()
        }
        moodLoading = false
    }

    // Hero carousel: mood picks (or a fallback mix), shown as big overlapping cards.
    val hero = moodResults.ifEmpty { continueListening.ifEmpty { libraryTracks } }

    LazyColumn(
        state = listState,
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(top = 8.dp, bottom = 120.dp),
        verticalArrangement = Arrangement.spacedBy(22.dp),
    ) {
        /* ---------------- mood chips ---------------- */
        item(key = "moods") {
            LazyRow(
                contentPadding = PaddingValues(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                itemsIndexed(MOODS) { _, (label, _) ->
                    MoodChip(label = label, selected = label == mood, onClick = { mood = label })
                }
            }
        }

        /* ---------------- quick picks (overlapping hero cards) ---------------- */
        if (moodLoading) {
            item(key = "hero-loading") {
                Box(
                    Modifier.fillMaxWidth().height(300.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    CircularProgressIndicator(Modifier.size(30.dp), strokeWidth = 3.dp)
                }
            }
        } else if (hero.isNotEmpty()) {
            item(key = "hero") {
                Column {
                    Text(
                        "Quick picks",
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.ExtraBold,
                        letterSpacing = (-0.02).sp,
                        modifier = Modifier.padding(horizontal = 16.dp),
                    )
                    Spacer(Modifier.height(12.dp))
                    // Negative spacing = cards slightly overlap each other, like
                    // the design reference.
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = 16.dp),
                        horizontalArrangement = Arrangement.spacedBy((-24).dp),
                    ) {
                        itemsIndexed(hero.take(8)) { i, t ->
                            HeroCard(
                                track = t,
                                isPlaying = t.id == currentTrackId && isPlaying,
                                onClick = { onPlayQueue(hero.take(8), i) },
                            )
                        }
                    }
                }
            }
        }

        /* ---------------- trending ---------------- */
        if (trending.isNotEmpty()) {
            item(key = "trending") {
                Column {
                    SectionRowHeader(
                        "Trending all-time",
                        "What the world plays on repeat",
                        onSeeAll = { onSeeAll("trending") },
                    )
                    Spacer(Modifier.height(12.dp))
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = 16.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        itemsIndexed(trending) { i, t ->
                            CoverCard(
                                track = t,
                                isPlaying = t.id == currentTrackId && isPlaying,
                                onClick = { onPlayQueue(trending, i) },
                            )
                        }
                    }
                }
            }
        }

        /* ---------------- continue listening ---------------- */
        if (continueListening.isNotEmpty()) {
            item(key = "continue") {
                Column {
                    SectionRowHeader(
                        "Continue listening",
                        "Picks up where you left off",
                        onSeeAll = { onSeeAll("history") },
                    )
                    Spacer(Modifier.height(12.dp))
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = 16.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        itemsIndexed(continueListening) { i, t ->
                            CoverCard(
                                track = t,
                                isPlaying = t.id == currentTrackId && isPlaying,
                                onClick = { onPlayQueue(continueListening, i) },
                            )
                        }
                    }
                }
            }
        }

        /* ---------------- for you ---------------- */
        if (recommendations.isNotEmpty()) {
            item(key = "foryou") {
                Column {
                    SectionRowHeader(
                        "For you",
                        "Based on what you usually play",
                        onSeeAll = { onSeeAll("foryou") },
                    )
                    Spacer(Modifier.height(12.dp))
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = 16.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        itemsIndexed(recommendations) { i, t ->
                            CoverCard(
                                track = t,
                                isPlaying = t.id == currentTrackId && isPlaying,
                                onClick = { onPlayQueue(recommendations, i) },
                            )
                        }
                    }
                }
            }
        }

        /* ---------------- from your library ---------------- */
        if (libraryTracks.isNotEmpty()) {
            item(key = "library-row") {
                Column {
                    SectionRowHeader(
                        "From your library",
                        "Bundled + offline + this phone",
                        onSeeAll = { onSeeAll("library") },
                    )
                    Spacer(Modifier.height(12.dp))
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = 16.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        itemsIndexed(libraryTracks) { i, t ->
                            CoverCard(
                                track = t,
                                isPlaying = t.id == currentTrackId && isPlaying,
                                onClick = { onPlayQueue(libraryTracks, i) },
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SectionRowHeader(title: String, subtitle: String, onSeeAll: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 16.dp).revealOnEnter(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(
                title,
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.ExtraBold,
                letterSpacing = (-0.02).sp,
            )
            Text(
                subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Box(
            Modifier
                .size(38.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.18f))
                .clickable(onClick = onSeeAll),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                AppIcons.ChevronRight,
                contentDescription = "See all",
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(18.dp),
            )
        }
    }
}

/** Big card for the overlapping hero carousel. */
@Composable
private fun HeroCard(track: Track, isPlaying: Boolean, onClick: () -> Unit) {
    Box(
        Modifier
            .padding(end = 14.dp)
            .width(280.dp)
            .height(330.dp)
            .clip(RoundedCornerShape(24.dp))
            .clickable(onClick = onClick),
    ) {
        Artwork(track.artworkUri, Modifier.fillMaxSize(), cornerRadius = 24.dp)
        // dark scrim so the title stays readable over any cover
        Box(
            Modifier
                .fillMaxSize()
                .background(
                    androidx.compose.ui.graphics.Brush.verticalGradient(
                        0.55f to androidx.compose.ui.graphics.Color.Transparent,
                        1f to androidx.compose.ui.graphics.Color.Black.copy(alpha = 0.66f),
                    )
                ),
        )
        Column(
            Modifier
                .align(Alignment.BottomStart)
                .padding(18.dp),
        ) {
            Text(
                track.title,
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.ExtraBold,
                color = androidx.compose.ui.graphics.Color.White,
                maxLines = 2,
                letterSpacing = (-0.02).sp,
            )
            Text(
                track.artist,
                style = MaterialTheme.typography.bodyMedium,
                color = androidx.compose.ui.graphics.Color.White.copy(alpha = 0.8f),
                maxLines = 1,
            )
        }
        Box(
            Modifier
                .align(Alignment.BottomEnd)
                .padding(16.dp)
                .size(56.dp)
                .clip(androidx.compose.foundation.shape.CircleShape)
                .background(MaterialTheme.colorScheme.primary),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                if (isPlaying) AppIcons.Pause else AppIcons.Play,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onPrimary,
            )
        }
    }
}
