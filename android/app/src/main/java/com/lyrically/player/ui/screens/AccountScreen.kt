package com.lyrically.player.ui.screens

import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.lyrically.player.data.Accounts
import com.lyrically.player.data.Cloud
import com.lyrically.player.ui.AppIcons
import com.lyrically.player.ui.Avatar
import com.lyrically.player.ui.revealOnEnter
import kotlinx.coroutines.launch

@Composable
fun AccountScreen(
    listState: LazyListState,
    sessionUser: String?,
    onAuthChanged: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var tab by remember { mutableIntStateOf(0) }
    var username by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var confirm by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }

    LazyColumn(
        state = listState,
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 140.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        item(key = "head") {
            Column(Modifier.revealOnEnter()) {
                Text(
                    "ACCOUNT",
                    style = MaterialTheme.typography.labelSmall,
                    letterSpacing = 0.16.sp,
                    color = MaterialTheme.colorScheme.primary,
                    fontWeight = FontWeight.Bold,
                )
                Text(
                    if (sessionUser != null) "Welcome back" else "Log in or register",
                    style = MaterialTheme.typography.headlineMedium,
                    fontWeight = FontWeight.ExtraBold,
                    letterSpacing = (-0.03).sp,
                )
            }
        }

        if (sessionUser != null) {
            item(key = "profile") {
                Card(
                    Modifier.fillMaxWidth().revealOnEnter(),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    shape = RoundedCornerShape(20.dp),
                ) {
                    Column(
                        Modifier.fillMaxWidth().padding(22.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Avatar(sessionUser, size = 84.dp)
                        Spacer(Modifier.height(12.dp))
                        Text(
                            sessionUser,
                            style = MaterialTheme.typography.headlineSmall,
                            fontWeight = FontWeight.ExtraBold,
                        )
                        Text(
                            if (Cloud.available) "Cloud sync is on — playlists and history back up to Firebase."
                            else "Your history, playlists and settings live on this device.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Spacer(Modifier.height(16.dp))
                        OutlinedButton(onClick = {
                            Cloud.signOut()
                            Accounts.logout(context)
                            onAuthChanged()
                        }) {
                            Icon(AppIcons.Power, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(8.dp))
                            Text("Log out")
                        }
                    }
                }
            }
        } else {
            item(key = "tabs") {
                TabRow(selectedTabIndex = tab) {
                    Tab(selected = tab == 0, onClick = { tab = 0; error = null }, text = { Text("Log in") })
                    Tab(selected = tab == 1, onClick = { tab = 1; error = null }, text = { Text("Register") })
                }
            }

            item(key = "form") {
                Card(
                    Modifier.fillMaxWidth().revealOnEnter(80),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    shape = RoundedCornerShape(20.dp),
                ) {
                    Column(Modifier.padding(20.dp)) {
                        OutlinedTextField(
                            value = username,
                            onValueChange = { username = it },
                            modifier = Modifier.fillMaxWidth(),
                            singleLine = true,
                            label = { Text("Username") },
                        )
                        Spacer(Modifier.height(10.dp))
                        OutlinedTextField(
                            value = password,
                            onValueChange = { password = it },
                            modifier = Modifier.fillMaxWidth(),
                            singleLine = true,
                            label = { Text("Password") },
                            visualTransformation = PasswordVisualTransformation(),
                        )
                        if (tab == 1) {
                            Spacer(Modifier.height(10.dp))
                            OutlinedTextField(
                                value = confirm,
                                onValueChange = { confirm = it },
                                modifier = Modifier.fillMaxWidth(),
                                singleLine = true,
                                label = { Text("Confirm password") },
                                visualTransformation = PasswordVisualTransformation(),
                            )
                        }
                        error?.let {
                            Spacer(Modifier.height(10.dp))
                            Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                        }
                        Spacer(Modifier.height(16.dp))
                        OutlinedButton(
                            onClick = {
                                val useCloud = Cloud.available && username.contains("@")
                                if (useCloud) {
                                    scope.launch {
                                        val result = if (tab == 0) {
                                            Cloud.login(username, password)
                                        } else {
                                            if (password != confirm) {
                                                Result.failure(IllegalArgumentException("Passwords don't match"))
                                            } else {
                                                Cloud.register(username.substringBefore('@'), username, password)
                                            }
                                        }
                                        result.fold(onSuccess = {
                                            runCatching { Cloud.pullLibrary(context) }
                                            error = null
                                            username = ""
                                            password = ""
                                            confirm = ""
                                            onAuthChanged()
                                        }, onFailure = {
                                            error = it.message ?: "Firebase sign-in failed"
                                        })
                                    }
                                } else {
                                    error = if (tab == 0) {
                                        Accounts.login(context, username, password)
                                    } else {
                                        if (password != confirm) "Passwords don't match"
                                        else Accounts.register(context, username, password)
                                    }
                                    if (error == null) {
                                        username = ""
                                        password = ""
                                        confirm = ""
                                        onAuthChanged()
                                    }
                                }
                            },
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Icon(
                                if (tab == 0) AppIcons.Enter else AppIcons.User,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp),
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(if (tab == 0) "Log in" else "Create account")
                        }
                        Spacer(Modifier.height(8.dp))
                        Text(
                            "Accounts are stored locally on this device — passwords are " +
                                "salted + PBKDF2-hashed, never plain text.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }
    }
}
