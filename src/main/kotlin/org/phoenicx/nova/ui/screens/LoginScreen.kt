package org.phoenicx.nova.ui.screens

import org.phoenicx.nova.i18n.tr
import androidx.compose.foundation.background
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Dns
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.automirrored.outlined.Login
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.QrCode2
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.phoenicx.nova.NovaApp
import org.phoenicx.nova.ui.components.NovaButton
import org.phoenicx.nova.ui.components.NovaLoader
import org.phoenicx.nova.ui.components.NovaTextField
import org.phoenicx.nova.ui.components.api
import org.phoenicx.nova.ui.theme.Nova
import org.phoenicx.nova.ui.theme.NovaType

@Composable
fun LoginScreen(onLoggedIn: () -> Unit, onCancel: (() -> Unit)? = null) {
    if (onCancel != null) org.phoenicx.nova.platform.BackHandler { onCancel() }
    val prefs = NovaApp.instance.prefs
    val scope = rememberCoroutineScope()
    var server by remember { mutableStateOf(prefs.server) }
    var user by remember { mutableStateOf("") }
    var pass by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var qcCode by remember { mutableStateOf<String?>(null) }
    var qcSecret by remember { mutableStateOf<String?>(null) }
    val serverRequester = remember { FocusRequester() }

    // Highlight the server box (without opening the keyboard) so Quick Connect is a few presses away
    // TV only: on phones this would pop up the keyboard straight away
    val tv = NovaApp.instance.isTv
    LaunchedEffect(Unit) { if (tv) { delay(100); runCatching { serverRequester.requestFocus() } } }
    // After a failed sign-in the buttons briefly disappear (loading), so put the highlight back on the Server box
    LaunchedEffect(error, busy) {
        if (tv && error != null && !busy) { delay(80); runCatching { serverRequester.requestFocus() } }
    }

    // Poll Quick Connect until approved from another device
    LaunchedEffect(qcSecret) {
        val secret = qcSecret ?: return@LaunchedEffect
        val base = api.normalizeServer(server)
        repeat(150) {
            delay(2000)
            val ok = runCatching { api.quickConnectCheck(base, secret) }.getOrDefault(false)
            if (ok) {
                runCatching { api.quickConnectFinish(base, secret) }
                    .onSuccess { onLoggedIn() }
                    .onFailure { error = it.message; qcSecret = null; qcCode = null }
                return@LaunchedEffect
            }
        }
        qcSecret = null; qcCode = null
        error = tr("Quick Connect timed out")
    }

    fun signIn() {
        if (busy) return
        if (server.isBlank()) { error = tr("Enter your server address first"); return }
        busy = true; error = null
        scope.launch {
            try {
                val base = api.normalizeServer(server)
                api.ping(base)
                api.login(base, user.trim(), pass)
                onLoggedIn()
            } catch (e: Exception) {
                error = e.message ?: tr("Couldn't sign in")
            } finally {
                busy = false
            }
        }
    }

    fun quickConnect() {
        if (busy) return
        if (server.isBlank()) { error = tr("Enter your server address first"); return }
        busy = true; error = null
        scope.launch {
            try {
                val base = api.normalizeServer(server)
                val (secret, code) = api.quickConnectInitiate(base)
                qcCode = code; qcSecret = secret
            } catch (e: Exception) {
                error = if ((e as? org.phoenicx.nova.data.ApiException)?.code in listOf(400, 401, 403))
                    tr("Quick Connect is disabled on this server") else e.message
            } finally {
                busy = false
            }
        }
    }

    val phone = org.phoenicx.nova.ui.theme.Lay.phone
    val layout: @Composable (brandMod: Modifier, cardMod: Modifier) -> Unit = { brandMod, cardMod ->
        // Brand side
        Column(brandMod, horizontalAlignment = if (phone) Alignment.CenterHorizontally else Alignment.Start) {
            androidx.compose.foundation.Image(
                painter = androidx.compose.ui.res.painterResource("drawable/logo_stacked.png"),
                contentDescription = null,
                modifier = Modifier.size(if (phone) 150.dp else 230.dp),
            )
            Spacer(Modifier.height(12.dp))
            Spacer(Modifier.height(12.dp))
            Text(tr("Your cinema, reimagined."), style = NovaType.Section.copy(fontWeight = FontWeight.Normal), color = Nova.TextDim)
        }

        // Glass card
        Box(
            Modifier
                .then(cardMod)
                .background(
                    Brush.verticalGradient(listOf(Nova.SurfaceHi.copy(alpha = 0.20f), Nova.Surface.copy(alpha = 0.40f))),
                    RoundedCornerShape(28.dp),
                )
                .border(1.dp, Nova.Stroke, RoundedCornerShape(28.dp))
                .padding(if (phone) 22.dp else 36.dp)
        ) {
            if (qcCode != null) {
                Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth()) {
                    Text(tr("QUICK CONNECT"), style = NovaType.Caption, color = Nova.Cyan)
                    Spacer(Modifier.height(18.dp))
                    Text(
                        qcCode!!.chunked(3).joinToString(" "),
                        style = NovaType.Display.copy(fontSize = 64.sp, letterSpacing = 8.sp),
                        color = Nova.Text,
                    )
                    Spacer(Modifier.height(18.dp))
                    Text(
                        tr("On your phone or computer, open Jellyfin → Profile → Quick Connect and enter this code."),
                        style = NovaType.Body, color = Nova.TextDim,
                    )
                    Spacer(Modifier.height(24.dp))
                    NovaButton(tr("Cancel")) { qcCode = null; qcSecret = null }
                }
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(18.dp)) {
                    Text(if (onCancel != null) tr("Add a profile") else tr("Sign in"), style = NovaType.Title, color = Nova.Text)
                    NovaTextField(server, { server = it }, tr("Server"), icon = Icons.Outlined.Dns,
                        keyboardType = KeyboardType.Text, placeholder = "your-server.com", focusRequester = serverRequester)
                    NovaTextField(user, { user = it }, tr("Username"), icon = Icons.Outlined.Person)
                    NovaTextField(pass, { pass = it }, tr("Password"), password = true, icon = Icons.Outlined.Lock,
                        imeAction = ImeAction.Done, onDone = { signIn() })
                    if (error != null) Text(error!!, style = NovaType.Label, color = Nova.Rose)
                    if (busy) Box(Modifier.fillMaxWidth().height(48.dp)) { NovaLoader() }
                    else Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        NovaButton(tr("Sign In"), Icons.AutoMirrored.Outlined.Login, primary = true) { signIn() }
                        NovaButton(tr("Quick Connect"), Icons.Outlined.QrCode2) { quickConnect() }
                    }
                    if (onCancel != null && !busy) NovaButton(tr("Back to profiles")) { onCancel() }
                }
            }
        }
        }
    if (phone) {
        // Phone (portrait): logo on top, sign-in card below; scrolls when the keyboard is open
        Column(
            Modifier.fillMaxSize().windowInsetsPadding(androidx.compose.foundation.layout.WindowInsets.displayCutout).imePadding().verticalScroll(rememberScrollState()).padding(horizontal = 18.dp, vertical = 28.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(20.dp, Alignment.CenterVertically),
        ) {
            layout(Modifier, Modifier.fillMaxWidth())
        }
    } else {
        Row(Modifier.fillMaxSize().padding(horizontal = 80.dp), verticalAlignment = Alignment.CenterVertically) {
            layout(Modifier.weight(1f), Modifier.width(460.dp))
        }
    }

}
