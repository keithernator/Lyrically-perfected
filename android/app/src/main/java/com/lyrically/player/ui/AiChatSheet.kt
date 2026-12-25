package com.lyrically.player.ui

import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import com.lyrically.player.data.Ai
import com.lyrically.player.data.AiChat
import kotlinx.coroutines.launch

/**
 * The AI chat sheet, opened by tapping the floating ✨ bubble. Shows the
 * session transcript (including 🔧 notes for every tool the assistant used),
 * quick-start chips, and an input row. Uses the configured FreeAI model.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AiChatSheet(onDismiss: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var input by remember { mutableStateOf("") }
    val msgs = AiChat.messages
    val busy = AiChat.busy.value
    val listState = rememberLazyListState()
    val scheme = MaterialTheme.colorScheme
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val aiLabel = remember { Ai.label(context) }

    fun send(text: String) {
        val t = text.trim()
        if (t.isEmpty() || AiChat.busy.value) return
        input = ""
        scope.launch {
            val r = AiChat.send(context, t)
            if (r is Ai.Result.Err) {
                Toast.makeText(context, "AI chat — ${r.code}: ${r.message}", Toast.LENGTH_LONG).show()
            }
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = scheme.background,
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
                .imePadding()
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("✨", style = MaterialTheme.typography.titleLarge)
                Spacer(Modifier.width(8.dp))
                Column(Modifier.weight(1f)) {
                    Text("AI chat", fontWeight = FontWeight.Bold)
                    Text(
                        aiLabel + " · can use tools to fix lyrics",
                        style = MaterialTheme.typography.labelSmall,
                        color = scheme.onSurfaceVariant,
                    )
                }
                if (msgs.isNotEmpty()) {
                    TextButton(onClick = { AiChat.clear() }) { Text("Clear") }
                }
            }

            if (msgs.isEmpty()) {
                Text(
                    "Ask anything about your music — or let me fix lyrics myself:",
                    style = MaterialTheme.typography.bodySmall,
                    color = scheme.onSurfaceVariant,
                )
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    QuickChip("Why don't my lyrics glow? Fix them", enabled = !busy) { send(it) }
                    QuickChip("Make the lyrics follow the song", enabled = !busy) { send(it) }
                    QuickChip("What can you do?", enabled = !busy) { send(it) }
                }
            }

            if (msgs.isNotEmpty()) {
                LazyColumn(
                    Modifier
                        .fillMaxWidth()
                        .heightIn(max = 420.dp),
                    state = listState,
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    items(msgs.size) { i ->
                        val m = msgs[i]
                        when (m.role) {
                            "user" -> Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.CenterEnd) {
                                Surface(
                                    color = scheme.primary,
                                    shape = RoundedCornerShape(16.dp, 16.dp, 4.dp, 16.dp),
                                    modifier = Modifier.widthIn(max = 300.dp),
                                ) {
                                    Text(
                                        m.text,
                                        Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                        color = scheme.onPrimary,
                                        style = MaterialTheme.typography.bodyMedium,
                                    )
                                }
                            }
                            "tool" -> Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                                Text(
                                    m.text,
                                    Modifier
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(scheme.surfaceVariant.copy(alpha = 0.6f))
                                        .padding(horizontal = 10.dp, vertical = 6.dp),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = scheme.onSurfaceVariant,
                                )
                            }
                            else -> Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.CenterStart) {
                                Surface(
                                    color = scheme.surfaceVariant,
                                    shape = RoundedCornerShape(16.dp, 16.dp, 16.dp, 4.dp),
                                    modifier = Modifier.widthIn(max = 300.dp),
                                ) {
                                    Text(
                                        m.text,
                                        Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                        color = scheme.onSurface,
                                        style = MaterialTheme.typography.bodyMedium,
                                    )
                                }
                            }
                        }
                    }
                }
            }

            if (busy) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
                    Spacer(Modifier.width(10.dp))
                    Text(
                        "The AI is thinking / using its tools…",
                        style = MaterialTheme.typography.labelMedium,
                        color = scheme.onSurfaceVariant,
                    )
                }
            }

            Row(verticalAlignment = Alignment.CenterVertically) {
                OutlinedTextField(
                    value = input,
                    onValueChange = { input = it },
                    modifier = Modifier.weight(1f),
                    placeholder = { Text("Ask about your music or lyrics…") },
                    shape = RoundedCornerShape(16.dp),
                    maxLines = 3,
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                    keyboardActions = KeyboardActions(onSend = { send(input) }),
                )
                Spacer(Modifier.width(8.dp))
                IconButton(onClick = { send(input) }, enabled = !busy && input.isNotBlank()) {
                    Icon(AppIcons.Enter, contentDescription = "Send", tint = scheme.primary)
                }
            }
        }
    }

    LaunchedEffect(msgs.size) {
        if (msgs.isNotEmpty()) listState.animateScrollToItem(msgs.size - 1)
    }
}

/** A one-tap suggested prompt for the empty chat. */
@Composable
private fun QuickChip(text: String, enabled: Boolean, onSend: (String) -> Unit) {
    OutlinedButton(onClick = { onSend(text) }, enabled = enabled) {
        Text(text, style = MaterialTheme.typography.labelLarge)
    }
}
