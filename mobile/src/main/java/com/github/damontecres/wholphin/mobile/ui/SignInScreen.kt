package com.github.damontecres.wholphin.mobile.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.github.damontecres.wholphin.mobile.MobileContainer
import com.github.damontecres.wholphin.mobile.MobileState

@Composable
fun SignInScreen(
    container: MobileContainer,
    state: MobileState,
) {
    var serverUrl by remember { mutableStateOf(state.serverUrl.ifBlank { "" }) }
    var username by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }

    GlassBackground(backdropUrl = null) {
        Column(
            modifier =
                Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 22.dp, vertical = 40.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            Text(
                text = "Wholphin",
                style = MaterialTheme.typography.displayLarge,
                fontWeight = FontWeight.Bold,
                color = Color.White,
            )
            Text(
                text = "Your Jellyfin library, on your phone",
                style = MaterialTheme.typography.bodyLarge,
                color = Color.White.copy(alpha = 0.7f),
                modifier = Modifier.padding(top = 8.dp, bottom = 28.dp),
            )

            Column(
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .glassSurface(scrim = 1f, elevation = 16.dp)
                        .padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                OutlinedTextField(
                    value = serverUrl,
                    onValueChange = { serverUrl = it },
                    label = { Text("Server address") },
                    placeholder = { Text("http://192.168.1.10:8096") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
                    modifier = Modifier.fillMaxWidth(),
                    enabled = state.quickConnect == null && !state.signingIn,
                )
                OutlinedTextField(
                    value = username,
                    onValueChange = { username = it },
                    label = { Text("User name") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                    enabled = state.quickConnect == null && !state.signingIn,
                )
                OutlinedTextField(
                    value = password,
                    onValueChange = { password = it },
                    label = { Text("Password") },
                    singleLine = true,
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                    modifier = Modifier.fillMaxWidth(),
                    enabled = state.quickConnect == null && !state.signingIn,
                )
                GlassPillButton(
                    text = if (state.signingIn) "Signing in…" else "Sign in",
                    onClick = { container.signIn(serverUrl, username, password) },
                    prominent = true,
                    enabled = !state.signingIn && state.quickConnect == null,
                    modifier = Modifier.fillMaxWidth(),
                )
                if (state.signingIn) {
                    CircularProgressIndicator(
                        color = Color.White,
                        modifier = Modifier.align(Alignment.CenterHorizontally),
                    )
                }
            }

            Spacer(Modifier.height(18.dp))
            val quick = state.quickConnect
            if (quick != null) {
                Column(
                    modifier =
                        Modifier
                            .fillMaxWidth()
                            .glassSurface(scrim = 1f, elevation = 16.dp)
                            .padding(20.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Text(
                        "Quick Connect",
                        style = MaterialTheme.typography.titleLarge,
                        color = Color.White,
                    )
                    Text(
                        "Enter this code in Jellyfin on another device",
                        style = MaterialTheme.typography.bodyMedium,
                        color = Color.White.copy(alpha = 0.7f),
                        modifier = Modifier.padding(top = 4.dp, bottom = 12.dp),
                    )
                    Text(
                        quick.code,
                        style = MaterialTheme.typography.displayLarge,
                        fontWeight = FontWeight.Bold,
                        color = Color.White,
                    )
                    Spacer(Modifier.height(14.dp))
                    GlassPillButton(text = "Cancel", onClick = container::cancelQuickConnect)
                }
            } else {
                GlassPillButton(
                    text = "Use Quick Connect",
                    onClick = { container.startQuickConnect(serverUrl) },
                    enabled = !state.signingIn,
                    modifier = Modifier.fillMaxWidth(),
                )
            }

            val error = state.error
            if (!error.isNullOrBlank()) {
                MessageLine(text = error, isError = true, modifier = Modifier.padding(top = 12.dp))
            }
        }
    }
}
