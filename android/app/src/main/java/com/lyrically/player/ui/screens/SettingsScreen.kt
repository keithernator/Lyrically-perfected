package com.lyrically.player.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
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
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.lyrically.player.BuildConfig
import com.lyrically.player.data.AlignedLyrics
import com.lyrically.player.data.Backgrounds
import com.lyrically.player.data.Cloud
import com.lyrically.player.data.Settings
import com.lyrically.player.data.Updater
import com.lyrically.player.ui.AppIcons
import com.lyrically.player.ui.revealOnEnter
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

@Composable
fun SettingsScreen(
    listState: LazyListState,
    darkTheme: Boolean,
    reduceMotion: Boolean,
    lowBattery: Boolean,
    onToggleTheme: () -> Unit,
    onToggleMotion: () -> Unit,
    onToggleLowBattery: () -> Unit,
    onBackgroundChanged: () -> Unit,
    onOpenLyrics: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var bgFile by remember { mutableStateOf(Backgrounds.file(context)) }
    var bgOpacity by remember { mutableStateOf(Settings.bgOpacity(context)) }
    var savingBg by remember { mutableStateOf(false) }

    var ytKey by remember { mutableStateOf(Settings.youtubeApiKey(context)) }
    var spId by remember { mutableStateOf(Settings.spotifyClientId(context)) }
    var spSecret by remember { mutableStateOf(Settings.spotifyClientSecret(context)) }
    var elKey by remember { mutableStateOf(Settings.elevenLabsApiKey(context)) }
    var oaKey by remember { mutableStateOf(Settings.openAiApiKey(context)) }
    var oaBase by remember { mutableStateOf(Settings.openAiBaseUrl(context)) }
    var secretsVisible by remember { mutableStateOf(false) }

    var aiHelp by remember { mutableStateOf(Settings.aiHelpEnabled(context)) }
    var aiSearch by remember { mutableStateOf(Settings.aiLyricsSearch(context)) }
    var aiKey by remember { mutableStateOf(Settings.aiKey(context)) }
    var aiBase by remember { mutableStateOf(Settings.aiBase(context)) }
    var aiModel by remember { mutableStateOf(Settings.aiModel(context)) }

    val photoPicker = rememberLauncherForActivityResult(
        ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            savingBg = true
            scope.launch {
                val ok = withContext(Dispatchers.IO) {
                    Backgrounds.importImage(context, uri)
                }
                bgFile = Backgrounds.file(context)
                savingBg = false
                if (ok) onBackgroundChanged()
            }
        }
    }

    LazyColumn(
        state = listState,
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 140.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        item(key = "head") {
            Column(Modifier.revealOnEnter()) {
                Text(
                    "SETTINGS",
                    style = MaterialTheme.typography.labelSmall,
                    letterSpacing = 0.16.sp,
                    color = MaterialTheme.colorScheme.primary,
                    fontWeight = FontWeight.Bold,
                )
                Text(
                    "Make it yours",
                    style = MaterialTheme.typography.headlineMedium,
                    fontWeight = FontWeight.ExtraBold,
                    letterSpacing = (-0.03).sp,
                )
            }
        }

        /* ------------- background image ------------- */
        item(key = "bg") {
            SettingsCard("Background image", "A blurry, transparent photo from your gallery behind the app") {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        Modifier
                            .size(64.dp)
                            .clip(RoundedCornerShape(14.dp)),
                        contentAlignment = Alignment.Center,
                    ) {
                        val f: File? = bgFile
                        if (f != null) {
                            AsyncImage(
                                model = f,
                                contentDescription = "Background preview",
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize(),
                            )
                        } else {
                            Icon(
                                AppIcons.Photo,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                    Spacer(Modifier.width(14.dp))
                    OutlinedButton(
                        onClick = {
                            photoPicker.launch(
                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                            )
                        },
                        enabled = !savingBg,
                    ) {
                        Text(if (savingBg) "Processing…" else if (bgFile != null) "Replace photo" else "Choose photo")
                    }
                    if (bgFile != null) {
                        Spacer(Modifier.width(8.dp))
                        OutlinedButton(onClick = {
                            scope.launch(Dispatchers.IO) { Backgrounds.clear(context) }
                            bgFile = null
                            onBackgroundChanged()
                        }) { Text("Remove") }
                    }
                }
                Spacer(Modifier.height(10.dp))
                Text(
                    "Opacity · ${(bgOpacity * 100).toInt()}%",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Slider(
                    value = bgOpacity,
                    onValueChange = { bgOpacity = it },
                    onValueChangeFinished = {
                        Settings.setBgOpacity(context, bgOpacity)
                        onBackgroundChanged()
                    },
                    valueRange = 0.05f..0.45f,
                )
            }
        }

        /* ------------- integrations ------------- */
        item(key = "integrations") {
            SettingsCard(
                "Integrations",
                "Keys stay on this device only — they are never sent anywhere else",
            ) {
                OutlinedTextField(
                    value = ytKey,
                    onValueChange = {
                        ytKey = it
                        Settings.setYoutubeApiKey(context, it)
                    },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    label = { Text("YouTube Data API key") },
                    supportingText = { Text("Enables in-app YouTube search and trending") },
                )
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(
                    value = spId,
                    onValueChange = {
                        spId = it
                        Settings.setSpotifyClientId(context, it)
                    },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    label = { Text("Spotify client ID") },
                )
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(
                    value = spSecret,
                    onValueChange = {
                        spSecret = it
                        Settings.setSpotifyClientSecret(context, it)
                    },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    label = { Text("Spotify client secret") },
                    visualTransformation = if (secretsVisible) VisualTransformation.None
                    else PasswordVisualTransformation(),
                )
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(
                    value = elKey,
                    onValueChange = {
                        elKey = it
                        Settings.setElevenLabsApiKey(context, it)
                    },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    label = { Text("ElevenLabs API key") },
                    supportingText = {
                        Text(
                            "Optional: when lyrics are missing, transcribe the song " +
                                "into word-timed lyrics with your ElevenLabs account"
                        )
                    },
                    visualTransformation = if (secretsVisible) VisualTransformation.None
                    else PasswordVisualTransformation(),
                )
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(
                    value = oaKey,
                    onValueChange = {
                        oaKey = it
                        Settings.setOpenAiApiKey(context, it)
                    },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    label = { Text("OpenAI API key") },
                    supportingText = {
                        Text(
                            "Optional: word-timed transcription (Whisper) for " +
                                "lyrics alignment — works with OpenAI or Groq"
                        )
                    },
                    visualTransformation = if (secretsVisible) VisualTransformation.None
                    else PasswordVisualTransformation(),
                )
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(
                    value = oaBase,
                    onValueChange = {
                        oaBase = it
                        Settings.setOpenAiBaseUrl(context, it)
                    },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    label = { Text("OpenAI base URL") },
                    placeholder = { Text("https://api.openai.com/v1") },
                    supportingText = { Text("Any OpenAI-compatible endpoint (Groq, local, …)") },
                )
                Spacer(Modifier.height(6.dp))
                OutlinedButton(onClick = { secretsVisible = !secretsVisible }) {
                    Text(if (secretsVisible) "Hide secrets" else "Show secrets")
                }
            }
        }

        /* ------------- AI assistant ------------- */
        item(key = "ai") {
            SettingsCard(
                "AI assistant",
                "FreeAI by default — helps find, correct and check lyrics",
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("AI help", fontWeight = FontWeight.SemiBold)
                        Text(
                            "Shows ✨ AI actions in the lyrics panel and search",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Switch(
                        checked = aiHelp,
                        onCheckedChange = {
                            aiHelp = it
                            Settings.setAiHelpEnabled(context, it)
                        },
                    )
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("Search lyrics with AI", fontWeight = FontWeight.SemiBold)
                        Text(
                            "When no lyrics source has the song, ask the AI (default on)",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Switch(
                        checked = aiSearch,
                        onCheckedChange = {
                            aiSearch = it
                            Settings.setAiLyricsSearch(context, it)
                        },
                    )
                }
                HorizontalDivider(Modifier.padding(vertical = 10.dp))
                OutlinedTextField(
                    value = aiKey,
                    onValueChange = {
                        aiKey = it
                        Settings.setAiKey(context, it)
                    },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    label = { Text("AI API key") },
                    supportingText = {
                        Text(
                            if (BuildConfig.FREEAI_API_KEY.isNotBlank())
                                "Leave blank to use the built-in FreeAI key (this build has one)"
                            else
                                "Leave blank to use the built-in key — this build has none, so add yours",
                        )
                    },
                    visualTransformation = if (secretsVisible) VisualTransformation.None
                    else PasswordVisualTransformation(),
                )
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(
                    value = aiBase,
                    onValueChange = {
                        aiBase = it
                        Settings.setAiBase(context, it)
                    },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    label = { Text("AI base URL") },
                    placeholder = { Text("https://www.freeai.com/api/v1") },
                    supportingText = { Text("Any OpenAI-compatible endpoint") },
                )
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(
                    value = aiModel,
                    onValueChange = {
                        aiModel = it
                        Settings.setAiModel(context, it)
                    },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    label = { Text("AI model") },
                    placeholder = { Text("auto/coding:free") },
                    supportingText = { Text("FreeAI's free coding model is the default") },
                )
            }
        }

        /* ------------- appearance ------------- */
        item(key = "lyrics") {
            val langOptions = listOf(
                "en" to "English", "fil" to "Filipino", "es" to "Español",
                "ko" to "한국어", "ja" to "日本語", "zh" to "中文",
                "id" to "Indonesia", "fr" to "Français", "de" to "Deutsch", "ar" to "العربية",
            )
            var lang by remember { mutableStateOf(Settings.lyricsLanguage(context)) }
            var translate by remember { mutableStateOf(Settings.translationEnabled(context)) }
            var align by remember { mutableStateOf(Settings.alignEngine(context)) }
            SettingsCard("Lyrics", "Providers, language and translation") {
                Row(
                    Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .clickable(onClick = onOpenLyrics)
                        .padding(vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        AppIcons.Lines,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                    )
                    Spacer(Modifier.width(12.dp))
                    Text(
                        "Enabled providers",
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.weight(1f),
                    )
                    Icon(AppIcons.ChevronRight, contentDescription = null)
                }
                HorizontalDivider(Modifier.padding(vertical = 10.dp))
                Text(
                    "Default language",
                    fontWeight = FontWeight.SemiBold,
                )
                Text(
                    "Original lyrics are shown with the translation underneath.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(10.dp))
                Row(
                    Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    langOptions.forEach { (code, label) ->
                        val selected = code == lang
                        Box(
                            Modifier
                                .clip(RoundedCornerShape(20.dp))
                                .background(
                                    if (selected) MaterialTheme.colorScheme.primary
                                    else MaterialTheme.colorScheme.surfaceVariant
                                )
                                .clickable {
                                    lang = code
                                    Settings.setLyricsLanguage(context, code)
                                }
                                .padding(horizontal = 16.dp, vertical = 9.dp),
                        ) {
                            Text(
                                label,
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.SemiBold,
                                color = if (selected) MaterialTheme.colorScheme.onPrimary
                                else MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
                Spacer(Modifier.height(12.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        "Show translation",
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.weight(1f),
                    )
                    Switch(
                        checked = translate,
                        onCheckedChange = {
                            translate = it
                            Settings.setTranslationEnabled(context, it)
                        },
                    )
                }
                HorizontalDivider(Modifier.padding(vertical = 10.dp))
                Text("Timings for plain lyrics", fontWeight = FontWeight.SemiBold)
                Text(
                    "When lyrics have no timestamps, force-align them to the audio " +
                        "so the highlight follows the words. Costs credits on your " +
                        "engine account once per song — the result is saved.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(10.dp))
                Row(
                    Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    listOf(
                        "" to "Auto", "elevenlabs" to "ElevenLabs",
                        "whisper" to "Whisper", "off" to "Off",
                    ).forEach { (code, label) ->
                        val selected = code == align
                        Box(
                            Modifier
                                .clip(RoundedCornerShape(20.dp))
                                .background(
                                    if (selected) MaterialTheme.colorScheme.primary
                                    else MaterialTheme.colorScheme.surfaceVariant
                                )
                                .clickable {
                                    align = code
                                    Settings.setAlignEngine(context, code)
                                }
                                .padding(horizontal = 16.dp, vertical = 9.dp),
                        ) {
                            Text(
                                label,
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.SemiBold,
                                color = if (selected) MaterialTheme.colorScheme.onPrimary
                                else MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
                Spacer(Modifier.height(12.dp))
                OutlinedButton(onClick = {
                    scope.launch(Dispatchers.IO) { AlignedLyrics.clearAll(context) }
                }) {
                    Text("Clear saved timings")
                }
            }
        }

        item(key = "cloud") {
            SettingsCard(
                "Cloud sync (Firebase)",
                if (Cloud.available) "Connected — accounts and playlists sync to your Firebase project"
                else "Not configured — add google-services.json (see android/README.md) to enable cloud accounts and sync",
            ) {
                Row(
                    Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(
                        Modifier
                            .size(10.dp)
                            .clip(CircleShape)
                            .background(
                                if (Cloud.available) MaterialTheme.colorScheme.primary
                                else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f)
                            )
                    )
                    Spacer(Modifier.width(12.dp))
                    Text(
                        if (Cloud.available) "Firebase ready — register or log in from the Account tab"
                        else "Everything still works locally without Firebase",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }

        item(key = "appearance") {
            SettingsCard("Appearance", null) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(AppIcons.Sparkle, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(10.dp))
                    Text("Dark mode", Modifier.weight(1f), fontWeight = FontWeight.SemiBold)
                    Switch(checked = darkTheme, onCheckedChange = { onToggleTheme() })
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(AppIcons.Sparkle, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(10.dp))
                    Column(Modifier.weight(1f)) {
                        Text("Reduce motion", fontWeight = FontWeight.SemiBold)
                        Text(
                            "Turn animations off",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Switch(checked = reduceMotion, onCheckedChange = { onToggleMotion() })
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(AppIcons.Power, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(10.dp))
                    Column(Modifier.weight(1f)) {
                        Text("Low battery mode", fontWeight = FontWeight.SemiBold)
                        Text(
                            "Karaoke star, trail and glow go quiet; position ticks slow down",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Switch(checked = lowBattery, onCheckedChange = { onToggleLowBattery() })
                }
            }
        }

        item(key = "updates") {
            SettingsCard("App updates", "New versions are found on GitHub and install themselves") {
                val appVersion = remember { Updater.currentVersion(context) }
                var autoUpdates by remember { mutableStateOf(Settings.autoUpdateCheck(context)) }
                var checkingUpdate by remember { mutableStateOf(false) }
                var updateMsg by remember { mutableStateOf("") }

                Text(
                    "Installed version: v$appVersion",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(8.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("Check automatically", fontWeight = FontWeight.SemiBold)
                        Text(
                            "On launch and about every 6 hours — notifies you \"update now or later\"",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Switch(
                        checked = autoUpdates,
                        onCheckedChange = {
                            autoUpdates = it
                            Settings.setAutoUpdateCheck(context, it)
                        },
                    )
                }
                Spacer(Modifier.height(10.dp))
                OutlinedButton(
                    enabled = !checkingUpdate,
                    onClick = {
                        checkingUpdate = true
                        updateMsg = ""
                        Updater.clearSnooze(context)
                        scope.launch {
                            val info = Updater.check(context)
                            checkingUpdate = false
                            if (info == null) {
                                updateMsg = "You're up to date ✓ (v$appVersion)"
                            } else {
                                updateMsg = "v" + info.version + " is available — see the notification"
                                Updater.notifyUpdate(context, info)
                            }
                        }
                    },
                ) {
                    Text(if (checkingUpdate) "Checking…" else "Check now")
                }
                if (updateMsg.isNotBlank()) {
                    Spacer(Modifier.height(6.dp))
                    Text(
                        updateMsg,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
            }
        }

        item(key = "about") {
            SettingsCard("About", null) {
                Text(
                    "Lyrically · perfected — v" + BuildConfig.VERSION_NAME + "\n" +
                        "Bundled music is generated procedurally (no copyright).\n" +
                        "Lyrics provided by LRCLIB.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun SettingsCard(
    title: String,
    subtitle: String?,
    content: @Composable ColumnScope.() -> Unit,
) {
    Card(
        Modifier.fillMaxWidth().revealOnEnter(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        shape = RoundedCornerShape(20.dp),
    ) {
        Column(Modifier.padding(18.dp)) {
            Text(
                title,
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.ExtraBold,
                letterSpacing = (-0.02).sp,
            )
            if (subtitle != null) {
                Text(
                    subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Spacer(Modifier.height(12.dp))
            content()
        }
    }
}
