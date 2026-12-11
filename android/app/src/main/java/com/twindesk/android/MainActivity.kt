// TwinDesk — Copyright (C) 2026 inukaasith. GPL-3.0, see LICENSE.
// The app's window, laid out like TwinDesk on the Mac: a sidebar with the TwinDesk logo and the
// pages in the Mac's groups (Display, Input, Share, More, then General and About), each page a
// heading with its main switch over cards of rows. On a phone held upright the sidebar becomes
// tabs along the bottom (the rest under More). The building blocks are in Ui.kt.
package com.twindesk.android

import android.Manifest
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.PowerManager
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.draganddrop.dragAndDropTarget
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draganddrop.DragAndDropEvent
import androidx.compose.ui.draganddrop.DragAndDropTarget
import androidx.compose.ui.draganddrop.mimeTypes
import androidx.compose.ui.draganddrop.toAndroidDragEvent
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

class MainActivity : ComponentActivity() {
    private var resumed = mutableStateOf(0)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(SystemBarStyle.dark(android.graphics.Color.TRANSPARENT), SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)) // always dark: light icons
        TwinService.start(this)
        setContent { LocaleProvider { Theme { App(Core.get(this), resumed.value) } } }
    }

    override fun onResume() {
        super.onResume()
        shown = true
        resumed.value++ // permissions may have changed in Settings
        Core.get(this).adb.check() // back from Settings: is wireless debugging on now?
        Core.get(this).hub.let { if (it.callsOn || it.messagesOn || it.mediaOn || it.filesOn) it.permsChanged() }
        Core.get(this).share.let { if (it.on && it.serving != it.allowed) it.core.bg.execute { it.sync() } } // All files access just allowed (or taken away)
    }

    override fun onPause() {
        super.onPause()
        shown = false
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        // In front: Android lets us read the clipboard now.
        if (hasFocus) Core.get(this).let { if (it.sync.get("clipboard", "out")) it.clip.sendCurrent(false) }
    }

    companion object {
        @Volatile var shown = false // on screen: Android lets us open a prompt (Hub.ask)
    }
}

// The pages, each with its one Aurora hue (the tile's icon colour) and the Mac's groups.
private enum class Tab(val title: String, val icon: ImageVector, val colors: List<Color>, val group: String) {
    // Overview: the computer itself, only while connected; Connection: pairing, Nearby, the link.
    Overview("Overview", Ico.overview, listOf(Hue.grey), ""),
    Connection("Connection", Ico.link, listOf(Hue.violet), ""),
    // On the computer, from this phone (Hub.kt): their settings here.
    Calls("Calls", Ico.call, listOf(Hue.green), "Phone"),
    Messages("Messages", Ico.message, listOf(Hue.green), "Phone"),
    Photos("Photos", Ico.photo, listOf(Hue.amber), "Phone"),
    FileAccess("File access", Ico.folder, listOf(Hue.green), "Phone"),
    Screen("Screen", Ico.display, listOf(Hue.pink), "Display"),
    Cursor("Mouse", Ico.cursor, listOf(Hue.violet), "Input"),
    Keyboard("Keyboard", Ico.keyboard, listOf(Hue.violet), "Input"),
    Remote("Remote", Ico.remote, listOf(Hue.violet), "Input"),
    Clipboard("Clipboard", Ico.clipboard, listOf(Hue.cyan), "Share"),
    Notifications("Notifications", Ico.bell, listOf(Hue.violet), "Share"),
    Files("Files", Ico.files, listOf(Hue.green), "Share"),
    Rezume("ReZume", Ico.rezume, listOf(Hue.cyan), "Share"),
    Sound("Sound", Ico.audio, listOf(Hue.pink), "More"),
    Camera("Camera", Ico.camera, listOf(Hue.amber), "More"),
    General("General", Ico.general, listOf(Hue.grey), "bottom"),
    About("About", Ico.about, listOf(Hue.grey), "bottom"),
}

// The bottom bar: Overview first while connected, Connection second; before that Connection first.
private fun bottom(core: Core) = if (core.host != null) listOf(Tab.Overview, Tab.Connection, Tab.Screen, Tab.Files) else listOf(Tab.Connection, Tab.Screen, Tab.Cursor, Tab.Files)
// Overview only while connected (elsewhere, Connection shows).
private fun shown(core: Core, t: Tab) = t != Tab.Overview || core.host != null

// The sidebar's green dot: the page's feature is on.
private fun isOn(core: Core, t: Tab): Boolean = when (t) {
    Tab.Screen -> core.screen.viewing
    Tab.Cursor -> core.kvm.linked && core.sync.get("cursor", "in")
    Tab.Keyboard -> core.sync.value("keyboard") == "true"
    Tab.Remote -> core.remote.active
    Tab.Clipboard -> core.sync.get("clipboard", "in") || core.sync.get("clipboard", "out")
    Tab.Notifications -> core.sync.get("notifs", "in") || core.sync.get("notifs", "out")
    Tab.Sound -> core.sync.get("audio", "in") || core.sync.get("audio", "out")
    Tab.Camera -> core.adb.camera.on
    Tab.Rezume -> core.rezume.on
    Tab.Calls -> core.hub.callsOn
    Tab.Messages -> core.hub.messagesOn
    Tab.Photos -> core.hub.mediaOn
    Tab.FileAccess -> core.hub.filesOn
    else -> false
} && core.host != null

private fun them(core: Core) = core.host?.name ?: core.hosts().firstOrNull()?.name ?: "the computer"

// Pages that can't work over Bluetooth and don't move the session onto Wi-Fi by themselves
// (sound streams over the network; the computer's Photos): shown as they are while the session
// is on Bluetooth, saying so, with Connect with Wi-Fi Direct (WifiGate).
private fun wifiOnly(core: Core, t: Tab) = (t == Tab.Sound || t == Tab.Photos) && core.host != null && core.link.ble

@Composable
fun App(core: Core, resumed: Int) {
    val v by core.version.collectAsState()
    @Suppress("UNUSED_EXPRESSION") v; @Suppress("UNUSED_EXPRESSION") resumed // re-read Core on every bump
    var tab by rememberSaveable { mutableStateOf(Tab.Connection) }
    // Connected: its Overview (from Connection); not connected: Connection in its place.
    val connected = core.host != null
    var wasConnected by rememberSaveable { mutableStateOf(false) }
    if (connected && !wasConnected && tab == Tab.Connection) tab = Tab.Overview
    wasConnected = connected
    if (!connected && tab == Tab.Overview) tab = Tab.Connection
    val BOTTOM = bottom(core)
    var more by rememberSaveable { mutableStateOf(false) }
    val wide = LocalConfiguration.current.screenWidthDp >= 600
    // Wireless debugging went off (MIUI / HyperOS): ask once per time it happens.
    var adbAsked by rememberSaveable { mutableStateOf(false) }
    if (!core.adb.off) adbAsked = false
    if (core.adb.off && !adbAsked && !core.link.ble) { // over Bluetooth it can't be used anyway
        val name = them(core)
        AlertDialog(
            onDismissRequest = { adbAsked = true },
            containerColor = pal.surface,
            title = { Text(l10n("Turn on wireless debugging"), color = pal.text) },
            text = {
                Text(
                    l10n("{arg0} uses it for this device’s screen, its mouse and keyboard here, and sound. ", name) +
                        l10n("Some phones (MIUI, HyperOS) switch it off after a Wi-Fi change, a screen lock or a restart.") + "\n\n" +
                        l10n("Settings opens at Developer options: switch USB debugging and Wireless debugging on, then come back."),
                    color = pal.muted,
                )
            },
            confirmButton = { TextButton(onClick = { adbAsked = true; core.adb.openSettings() }) { Text(l10n("Open Settings"), color = pal.accent) } },
            dismissButton = { TextButton(onClick = { adbAsked = true }) { Text(l10n("Not now"), color = pal.muted) } },
        )
    }

    // A computer wants to pair, or its code is up: over whatever page is open, not only the
    // notification and the Overview.
    core.invite?.let { inv ->
        AlertDialog(
            onDismissRequest = {},
            containerColor = pal.surface,
            title = { Text(l10n("{arg0} wants to pair", inv.name), color = pal.text) },
            text = { Text(l10n("Press Pair to pair this device with {arg0}. You’ll check that both show the same code.", inv.name), color = pal.muted) },
            confirmButton = { TextButton(onClick = { core.pair(inv) }) { Text(l10n("Pair"), color = pal.accent) } },
            dismissButton = { TextButton(onClick = { core.dismissInvite() }) { Text(l10n("Not now"), color = pal.muted) } },
        )
    }
    core.link.pair?.takeIf { it.phase == "code" && !it.wired }?.let { p ->
        AlertDialog(
            onDismissRequest = {},
            containerColor = pal.surface,
            title = { Text(l10n("Pair with {arg0}?", p.name), color = pal.text) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(l10n("Check that {arg0} shows the same code.", p.name), color = pal.muted)
                    Text("${p.code.take(3)} ${p.code.drop(3)}", fontSize = 40.sp, fontFamily = GeistMono, fontWeight = FontWeight.Light, letterSpacing = 4.sp, color = pal.text)
                }
            },
            confirmButton = { TextButton(onClick = { core.link.confirmCode() }) { Text(l10n("Codes match"), color = pal.accent) } },
            dismissButton = { TextButton(onClick = { core.link.cancelPairing() }) { Text(l10n("Cancel"), color = pal.muted) } },
        )
    }

    // Setup first while something needed isn't allowed (Skip for now remembers what was skipped).
    val ctx = LocalContext.current
    var setupDone by rememberSaveable { mutableStateOf(false) }
    if (!setupDone && SetupCheck.shouldShow(ctx, core)) return SetupScreen(core, ctx, v + resumed) { setupDone = true }
    // The wireless debugging guide when opened from General › Setup / Cursor (Overview has it as a card).
    if (Guide.open.value) return WirelessGuide(core, ctx, v + resumed)

    Box(Modifier.fillMaxSize().background(pal.content)) {
        if (wide) {
            Row(Modifier.safeDrawingPadding()) {
                Sidebar(core, v, tab) { tab = it }
                Box(Modifier.width(1.dp).fillMaxHeight().background(pal.line))
                Page(core, v, tab, Modifier.weight(1f))
            }
        } else {
            Column(Modifier.safeDrawingPadding()) {
                TopIdentity(core, v)
                if (more) MoreList(core, v, BOTTOM, Modifier.weight(1f)) { tab = it; more = false }
                else Page(core, v, tab, Modifier.weight(1f))
                Box(Modifier.fillMaxWidth().height(1.dp).background(pal.line))
                NavigationBar(containerColor = pal.sidebar, tonalElevation = 0.dp) {
                    val item = @Composable { label: String, icon: ImageVector, colors: List<Color>, selected: Boolean, go: () -> Unit ->
                        NavigationBarItem(
                            selected = selected, onClick = go,
                            icon = { Tile(icon, colors, 28, on = selected) }, // in their colours, selected or not
                            label = { Text(label, maxLines = 1, fontSize = 11.sp, fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal) },
                            colors = NavigationBarItemDefaults.colors(selectedTextColor = pal.text, indicatorColor = Color(0x14FFFFFF), unselectedTextColor = pal.muted),
                        )
                    }
                    for (t in BOTTOM) item(t.title, t.icon, t.colors, !more && tab == t) { tab = t; more = false }
                    item("More", Ico.more, listOf(Hue.grey), more || tab !in BOTTOM) { more = true }
                }
            }
        }
    }
}

// The top of the sidebar: the logo, TwinDesk, and who is connected (the Mac's `.identity`).
@Composable
private fun Identity(core: Core, v: Int, logo: Int) {
    @Suppress("UNUSED_EXPRESSION") v // redraw on every Core change (Compose skips unread parameters)
    Row(verticalAlignment = Alignment.CenterVertically) {
        Logo(logo)
        Column(Modifier.padding(start = 12.dp)) {
            Text("DuoDesk", fontWeight = FontWeight.SemiBold, fontSize = 17.sp, letterSpacing = (-0.2).sp, color = pal.text)
            Row(verticalAlignment = Alignment.CenterVertically) {
                val h = core.host
                Dot(when { h != null -> pal.good; core.link.pair != null || core.link.state == "connecting" -> pal.warn; else -> pal.faint }, 7)
                Text(
                    when {
                        h != null -> h.name + " · " + core.net.via + (core.link.rttMs?.let { " · $it ms" } ?: "")
                        core.link.pair != null -> "Pairing…"
                        core.link.state == "connecting" -> l10n("Connecting…")
                        else -> "Not connected"
                    },
                    color = pal.muted, fontSize = 12.5.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(start = 6.dp),
                )
            }
        }
    }
}

@Composable
private fun Sidebar(core: Core, v: Int, tab: Tab, go: (Tab) -> Unit) {
    @Suppress("UNUSED_EXPRESSION") v // redraw on every Core change (Compose skips unread parameters)
    Column(Modifier.width(250.dp).fillMaxHeight().background(pal.sidebar).verticalScroll(rememberScrollState()).padding(horizontal = 10.dp, vertical = 14.dp)) {
        Box(Modifier.padding(start = 4.dp, bottom = 18.dp)) { Identity(core, v, 54) }
        var group: String? = null
        for (t in Tab.entries.filter { shown(core, it) }) {
            if (t.group == "bottom" && group != "bottom") Box(Modifier.padding(horizontal = 8.dp, vertical = 8.dp).fillMaxWidth().height(1.dp).background(pal.line))
            else if (group != null && t.group != group) Spacer(Modifier.height(10.dp))
            group = t.group
            NavItem(t.icon, t.colors, t.title, tab == t, isOn(core, t)) { go(t) }
        }
    }
}

@Composable
private fun TopIdentity(core: Core, v: Int) {
    @Suppress("UNUSED_EXPRESSION") v // redraw on every Core change (Compose skips unread parameters)
    Box(Modifier.fillMaxWidth().background(pal.sidebar).padding(horizontal = 16.dp, vertical = 10.dp)) { Identity(core, v, 40) }
}

@Composable
private fun MoreList(core: Core, v: Int, BOTTOM: List<Tab>, modifier: Modifier, go: (Tab) -> Unit) {
    @Suppress("UNUSED_EXPRESSION") v // redraw on every Core change (Compose skips unread parameters)
    Column(modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(20.dp)) {
        PageHead("More", "")
        MacCard {
            Tab.entries.filter { it !in BOTTOM && shown(core, it) }.forEachIndexed { i, t ->
                Column {
                    if (i > 0) Box(Modifier.padding(start = 58.dp).fillMaxWidth().height(1.dp).background(pal.line))
                    Row(Modifier.fillMaxWidth().clickable { go(t) }.padding(horizontal = 16.dp, vertical = 11.dp), verticalAlignment = Alignment.CenterVertically) {
                        Tile(t.icon, t.colors, 30)
                        Text(t.title, color = pal.text, fontSize = 16.sp, modifier = Modifier.padding(start = 12.dp).weight(1f))
                        if (wifiOnly(core, t)) Text("Wi-Fi Direct", color = pal.muted, fontSize = 12.sp)
                        if (isOn(core, t)) Dot(pal.good, 7)
                        Text("›", color = pal.faint, fontSize = 20.sp, modifier = Modifier.padding(start = 8.dp))
                    }
                }
            }
        }
    }
}

@Composable
private fun Page(core: Core, v: Int, tab: Tab, modifier: Modifier) {
    @Suppress("UNUSED_EXPRESSION") v // redraw on every Core change (Compose skips unread parameters)
    Column(modifier.fillMaxHeight().verticalScroll(rememberScrollState()).padding(horizontal = 24.dp, vertical = 20.dp)) {
        Column(Modifier.widthIn(max = 820.dp)) {
            when (tab) {
                Tab.Overview -> OverviewPage(core, v, connection = false)
                Tab.Connection -> OverviewPage(core, v, connection = true)
                Tab.Calls -> CallsPage(core, v)
                Tab.Messages -> MessagesPage(core, v)
                Tab.Photos -> PhotosPage(core, v)
                Tab.FileAccess -> FileAccessPage(core, v)
                Tab.Screen -> ScreenPage(core, v)
                Tab.Cursor -> CursorPage(core, v)
                Tab.Keyboard -> KeyboardPage(core, v)
                Tab.Remote -> RemotePage(core, v)
                Tab.Clipboard -> ClipboardPage(core, v)
                Tab.Notifications -> NotificationsPage(core, v)
                Tab.Files -> FilesPage(core, v)
                Tab.Rezume -> RezumePage(core, v)
                Tab.Sound -> SoundPage(core, v)
                Tab.Camera -> CameraPage(core, v)
                Tab.General -> GeneralPage(core, v)
                Tab.About -> AboutPage(core, v)
            }
            Spacer(Modifier.height(24.dp))
        }
    }
}

@Composable
private fun Primary(label: String, onClick: () -> Unit) = PrimaryButton(label, onClick = onClick)

@Composable
private fun Secondary(label: String, onClick: () -> Unit) = SecondaryButton(label, onClick = onClick)

@Composable
private fun NotConnected(core: Core, v: Int) {
    @Suppress("UNUSED_EXPRESSION") v // redraw on every Core change (Compose skips unread parameters)
    Note(l10n("Not connected. Connect to {arg0} on the Overview page.", them(core)), "warn")
}

// ---- Overview ----

@Composable
// One page, two halves: Connection (pairing, the link, Nearby, Switch to, Bluetooth, Scan QR code)
// and Overview (the link, the computer's controls, every feature's switches; only while connected).
private fun OverviewPage(core: Core, v: Int, connection: Boolean) {
    @Suppress("UNUSED_EXPRESSION") v // redraw on every Core change (Compose skips unread parameters)
    val link = core.link
    val host = core.host
    val me = core.store.deviceName
    val ip = remember(v) { core.adb.address() } // this phone's Wi-Fi address, for pairing by address on the computer
    if (!connection && host != null) PageHead(host.name, listOfNotNull(l10n("Connected"), core.net.via, link.rttMs?.let { "$it ms" }).joinToString(" · "), localizeTitle = false)
    else if (LocalConfiguration.current.screenWidthDp >= 600) PageHead("Connection", listOf(me, ip).filter { it.isNotEmpty() }.joinToString(" · "))
    else PageHead("Connection", listOf(me, ip).filter { it.isNotEmpty() }.joinToString(" · "))

    if (connection) core.invite?.let { inv ->
        Note(l10n("{arg0} wants to pair with this device.", inv.name))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(bottom = 16.dp)) {
            Primary("Pair") { core.pair(inv) }
            Secondary("Not now") { core.dismissInvite() }
        }
    }
    if (connection) link.pair?.let { p ->
        MacCard("Pairing with ${p.name}") {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                when (p.phase) {
                    "code", "waiting" -> if (p.wired) {
                        Text(l10n("On the USB cable. Click Allow on {arg0}.", p.name), color = pal.text)
                        Secondary("Cancel") { link.cancelPairing() }
                    } else {
                        Text(l10n("Check that {arg0} shows the same code.", p.name), color = pal.text)
                        Text("${p.code.take(3)} ${p.code.drop(3)}", fontSize = 40.sp, fontFamily = GeistMono, fontWeight = FontWeight.Light, letterSpacing = 4.sp, color = pal.text)
                        if (p.phase == "code") Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Primary("Codes match") { link.confirmCode() }
                            Secondary("Cancel") { link.cancelPairing() }
                        } else Text(l10n("Waiting for Allow on {arg0}…", p.name), color = pal.muted)
                    }
                    "failed" -> {
                        Text(p.error, color = pal.bad)
                        Secondary("OK") { link.cancelPairing() }
                    }
                    else -> {
                        Text(if (p.ble) "Connecting over Bluetooth…" else l10n("Connecting…"), color = pal.muted)
                        Secondary("Cancel") { link.cancelPairing() }
                    }
                }
            }
        }
    }

    // The hero: this device, the link, the computer (the Mac's `.hero`).
    MacCard(glow = host != null) {
        Row(Modifier.padding(horizontal = 16.dp, vertical = 22.dp), verticalAlignment = Alignment.CenterVertically) {
            Device(me, phone = true, Modifier.weight(1f))
            Column(Modifier.weight(0.9f), horizontalAlignment = Alignment.CenterHorizontally) {
                Box(Modifier.fillMaxWidth().height(3.dp).clip(RoundedCornerShape(2.dp)).background(
                    if (host != null) SpecBrush else Brush.horizontalGradient(listOf(pal.trackOff, pal.trackOff)),
                ))
                Text(
                    when { host != null -> listOfNotNull(core.net.via, link.rttMs?.let { "$it ms" }).joinToString(" · ").ifEmpty { "Connected" }; link.state == "connecting" -> l10n("Connecting…"); link.pair != null -> "Pairing…"; else -> "Not connected" },
                    color = pal.muted, fontSize = 11.sp, maxLines = 2, lineHeight = 13.sp, textAlign = TextAlign.Center, modifier = Modifier.padding(top = 8.dp),
                )
            }
            Device(them(core), phone = false, Modifier.weight(1f))
        }
        Text(
            when {
                host != null -> "Connected"
                link.message.isNotEmpty() -> link.message
                core.hosts().isNotEmpty() -> l10n("Tap Connect, or click this device on your Mac.")
                else -> l10n("Pick a computer below, or pair by address.")
            },
            color = pal.muted, fontSize = 12.5.sp, lineHeight = 17.sp, textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth().padding(start = 20.dp, end = 20.dp, bottom = 14.dp),
        )
        // Wireless debugging not set up (or off): one line under Connected, with the way to fix it.
        // Reached anyway (adb's TCP mode, on a direct Wi-Fi link): nothing to fix.
        // Over Bluetooth: greyed out, it only works over Wi-Fi.
        val adbBle = core.link.ble
        if (host != null && !core.adb.paired && (adbBle || core.adb.setupNeeded || !core.adb.wifiDebugging)) Row(
            Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, bottom = 14.dp).clip(RoundedCornerShape(14.dp)).background(if (adbBle) pal.hover else pal.warn.copy(alpha = 0.12f)).padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                if (adbBle) l10n("Wireless debugging: only available over Wi-Fi. You’re connected to {arg0} over Bluetooth.", host.name)
                else if (core.adb.setupNeeded) l10n("Wireless debugging isn’t set up. {arg0} needs it to show this screen and control it through ADB.", host.name)
                else l10n("Wireless debugging is off. {arg0} needs it to show this screen and control it through ADB.", host.name),
                color = if (adbBle) pal.muted else pal.text, fontSize = 12.5.sp, lineHeight = 17.sp, modifier = Modifier.weight(1f).padding(end = 8.dp),
            )
            if (!adbBle) { if (core.adb.setupNeeded) Secondary("Set up") { Guide.open.value = true } else Secondary("Turn on") { core.adb.turnOn() } }
        }
        if (host != null) {
            val show = { core.ctx.startActivity(Intent(core.ctx, ViewerActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
            // On Bluetooth: a direct Wi-Fi link on request, or made for files and screens: Back to Bluetooth ends it (both sides).
            val onWifi = core.net.wanted("user") || core.net.linked
            val wifiLabel = if (onWifi) "Back to Bluetooth" else if (core.link.ble) "Connect with Wi-Fi Direct" else null
            val wifiClick = { if (onWifi) core.net.drop() else core.net.need("user"); core.changed() }
            if (LocalConfiguration.current.screenWidthDp >= 600) {
                Row(Modifier.fillMaxWidth().padding(bottom = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally)) {
                    Primary(l10n("Show {arg0}’s screen", host.name), show)
                    if (wifiLabel != null) Secondary(wifiLabel) { wifiClick() }
                    Secondary("Disconnect") { core.disconnect() }
                }
            } else {
                // A phone: one button per line, inside the card's padding.
                Column(Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, bottom = 16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    PrimaryButton(l10n("Show {arg0}’s screen", host.name), Modifier.fillMaxWidth(), onClick = show)
                    if (wifiLabel != null) SecondaryButton(wifiLabel, Modifier.fillMaxWidth()) { wifiClick() }
                    SecondaryButton("Disconnect", Modifier.fillMaxWidth()) { core.disconnect() }
                }
            }
        }
    }


    // The computer's own controls (dev.state, DevCtl.kt): ring, lock, sleep, Bluetooth, Do not disturb, volume.
    if (!connection && host != null) ComputerCard(core, host.name)

    // The other paired computers, while connected: Switch (Take over when nearby) lets this one go and connects that one.
    if (connection && host != null) {
        val others = core.hosts().filter { it.id != host.id }
        if (others.isNotEmpty()) MacCard("Switch to") {
            others.forEachIndexed { i, h ->
                val near = core.isNear(h.id)
                MacRow(h.name, if (near && !core.discovery.found.containsKey(h.id)) "Nearby over Bluetooth · paired" else if (near) "Nearby · paired" else "Paired · not nearby", i == 0, localizeLabel = false) {
                    Secondary(if (near) "Take over" else "Switch") { core.switchTo(h) }
                }
            }
        }
        MacCard { BleSwitch(core, l10n("Allow Nearby devices on the General page"), first = true) }
    }

    if (!connection && host != null) {
        val wide = LocalConfiguration.current.screenWidthDp >= 840
        val m2p = @Composable { mod: Modifier ->
            MacCard(modifier = mod) {
                DirHead(host.name, false, me, true)
                SwitchRow("Screen", "Open it on the Screen page", core.screen.viewing, first = true) { if (it) core.ctx.startActivity(Intent(core.ctx, ViewerActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
                SwitchRow("Sound", "", core.sync.get("audio", "in")) { core.sync.set("audio", "in", it) }
                SwitchRow("Mouse and keyboard", "", core.sync.get("cursor", "in")) { core.sync.set("cursor", "in", it) }
                SwitchRow("Clipboard", "", core.sync.get("clipboard", "in")) { core.sync.set("clipboard", "in", it) }
                SwitchRow("Notifications", "", core.sync.get("notifs", "in")) { core.sync.set("notifs", "in", it) }
            }
        }
        val p2m = @Composable { mod: Modifier ->
            MacCard(modifier = mod) {
                DirHead(me, true, host.name, false)
                SwitchRow("Sound", soundHint(core), core.sync.get("audio", "out"), first = true) { core.sync.set("audio", "out", it) }
                SoundStart(core)
                SwitchRow("Clipboard", "", core.sync.get("clipboard", "out")) { core.sync.set("clipboard", "out", it) }
                SwitchRow("Notifications", if (core.notifs.hasAccess) "" else if (!core.notifs.supported) l10n("Needs DuoDesk with notifications (Notifications page)") else "Needs Notification access (General)", core.sync.get("notifs", "out")) { core.sync.set("notifs", "out", it) }
                // Calls, Messages and Photos, when the computer has them: what each needs is asked for as it's switched on.
                if (core.hub.peer) for (what in listOf("calls", "messages", "media", "files")) {
                    val perm = core.hub.perm(what)
                    val on = core.hub.on(what)
                    SwitchRow(
                        Hub.label(what),
                        when {
                            perm == "none" && what == "files" -> "Needs Android 11 or later"
                            perm == "none" -> l10n("Needs DuoDesk with notifications (Notifications page)")
                            on && perm == "ask" && what == "files" -> l10n("Allow All files access: switch it on again")
                            on && perm == "ask" -> l10n("Tap Allow on the prompt, or switch it on again")
                            on && perm == "partial" && what == "media" -> l10n("Only the photos you chose")
                            on && perm == "partial" -> l10n("Some access is missing: switch it on again to allow it")
                            what == "calls" -> l10n("Answer and make calls on {arg0}", host.name)
                            what == "messages" -> l10n("Read and send texts on {arg0}", host.name)
                            what == "files" -> l10n("Browse this phone’s storage on {arg0}, no ADB", host.name)
                            else -> l10n("See and save them on {arg0}", host.name)
                        },
                        on, enabled = perm != "none",
                    ) {
                        core.hub.set(what, it)
                        if (it && perm != "ok") core.ctx.startActivity(Intent(core.ctx, PermActivity::class.java).putExtra("what", what).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                    }
                }
            }
        }
        if (wide) Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) { m2p(Modifier.weight(1f)); p2m(Modifier.weight(1f)) }
        else { m2p(Modifier); p2m(Modifier) }
    }

    if (host == null) MacCard("Nearby") {
        val hosts = core.hosts()
        // The computer's QR code (Connection there): an extra way, next to these.
        val act = LocalContext.current
        MacRow("Scan a QR code", "Connection › Pair a phone with a QR code, on the computer", true) { Secondary("Scan") { scanQr(act) } }
        var first = false
        for (h in hosts) {
            val near = core.isNear(h.id)
            MacRow(h.name, if (link.state == "connecting" && link.host?.id == h.id) l10n("Connecting…") else if (near && !core.discovery.found.containsKey(h.id)) "Nearby over Bluetooth · paired" else if (near) "Nearby · paired" else "Paired · not nearby", first, localizeLabel = false) {
                TextButton(onClick = { core.forget(h.id) }) { Text(l10n("Forget"), color = pal.bad) }
                // Nearby: Take over (a phone's hello takes the computer from whoever has it).
                Primary(if (near) "Take over" else "Connect") { core.connect(h) }
            }
            first = false
        }
        for (f in core.nearby().filter { f -> hosts.none { it.id == f.id } }) {
            MacRow(f.name, "${if (f.os == "mac") "Mac" else if (f.os == "linux") "Linux" else "PC"} · ${if (f.address.startsWith("ble:") || f.address.startsWith("blp:")) "Bluetooth" else f.address}", first, localizeLabel = false) { Secondary("Pair") { core.pair(f) } }
            first = false
        }
        if (first) MacRow("Looking for computers…", if (core.bleOn && core.ble.allowed()) l10n("Open DuoDesk on your computer (same Wi-Fi, or Bluetooth on)") else l10n("Open DuoDesk on your computer (same Wi-Fi)"), true)
        BleSwitch(core, l10n("Allow Nearby devices on the General page"))
        var addr by remember { mutableStateOf("") }
        Box(Modifier.padding(start = 16.dp).fillMaxWidth().height(1.dp).background(pal.line))
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(l10n("Pair by address"), color = pal.text, fontSize = 15.sp)
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(addr, { addr = it }, placeholder = { Text("192.168.1.20", color = pal.faint) }, singleLine = true, modifier = Modifier.weight(1f),
                    textStyle = LocalTextStyle.current.copy(fontSize = 15.sp, color = pal.text), shape = RoundedCornerShape(14.dp),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri))
                Secondary("Pair") { if (addr.isNotBlank()) core.pairAddress(addr) }
            }
        }
    }
}

// The connected computer's controls, when it has them (an older TwinDesk says nothing: no card).
@Composable
private fun ComputerCard(core: Core, name: String) {
    val c = core.dev.computer ?: return
    val can = c.optJSONObject("can") ?: return
    if (can.length() == 0) return
    MacCard(name, localizeTitle = false) {
        val ringing = c.optBoolean("ringing")
        Row(Modifier.fillMaxWidth().padding(16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (can.optBoolean("ring")) SecondaryButton(if (ringing) "Stop" else "Ring", Modifier.weight(1f), color = if (ringing) pal.bad else Color.Unspecified) {
                core.dev.ask(if (ringing) "ringStop" else "ring")
            }
            if (can.optBoolean("lock")) SecondaryButton("Lock", Modifier.weight(1f)) { core.dev.ask("lock") }
            if (can.optBoolean("sleep")) SecondaryButton("Sleep", Modifier.weight(1f)) { core.dev.ask("sleep") }
        }
        var first = true
        if (can.optBoolean("bluetooth") && c.has("bluetooth")) { SwitchRow("Bluetooth", "On $name", c.optBoolean("bluetooth"), first = first) { core.dev.ask("bluetooth", "on" to it) }; first = false }
        if (can.optBoolean("dnd") && c.has("dnd")) { SwitchRow("Do not disturb", "On $name", c.optBoolean("dnd"), first = first) { core.dev.ask("dnd", "on" to it) }; first = false }
        if (can.optBoolean("volume") && c.has("volume")) {
            if (!first) Box(Modifier.padding(start = 16.dp).fillMaxWidth().height(1.dp).background(pal.line))
            Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp)) {
                Text(l10n("Volume"), color = pal.text, fontSize = 15.sp)
                MacSlider(c.optDouble("volume").toFloat(), 0f..1f, 0, { "${(it * 100).toInt()}%" }) { core.dev.ask("volume", "level" to it.toDouble()) }
            }
        }
    }
}

// TwinDesk's own Scan QR code: Google's code scanner where the phone has it (no camera permission
// here), else the camera app (it opens twindesk:// links too: QrActivity).
fun scanQr(ctx: android.content.Context) {
    val ok = runCatching {
        val opts = com.google.mlkit.vision.codescanner.GmsBarcodeScannerOptions.Builder()
            .setBarcodeFormats(com.google.mlkit.vision.barcode.common.Barcode.FORMAT_QR_CODE).build()
        com.google.mlkit.vision.codescanner.GmsBarcodeScanning.getClient(ctx, opts).startScan()
            .addOnSuccessListener { b -> if (!QrActivity.open(ctx, b.rawValue.orEmpty())) android.widget.Toast.makeText(ctx, localizedText(ctx, "That isn’t a DuoDesk pairing code"), android.widget.Toast.LENGTH_SHORT).show() }
            .addOnFailureListener { openCamera(ctx) }
    }.isSuccess
    if (!ok) openCamera(ctx)
}

private fun openCamera(ctx: android.content.Context) {
    android.widget.Toast.makeText(ctx, localizedText(ctx, "Scan it with the camera app: it opens DuoDesk"), android.widget.Toast.LENGTH_LONG).show()
    runCatching { ctx.startActivity(Intent(android.provider.MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
}

// Bluetooth with computers (Overview and General, as on the computers): for one that isn't on this
// network. Off by itself while the session is on the same Wi-Fi, on again when that drops (Core.bleTick).
@Composable
private fun BleSwitch(core: Core, askHint: String, first: Boolean = false) {
    val ctx = LocalContext.current
    val name = them(core)
    val link = core.link
    val allowed = (Ble.permissions() + BleServe.permissions() + Direct.permission()).all { ctx.checkSelfPermission(it) == android.content.pm.PackageManager.PERMISSION_GRANTED }
    SwitchRow("Bluetooth with computers", when {
        !core.bleOn -> l10n("Only computers on this network or a USB cable connect")
        !core.ble.radioOn -> l10n("Bluetooth is off on this device")
        !allowed -> askHint
        core.bleWifiOff && link.connected && core.net.via == "Wi-Fi" -> l10n("Off while you’re on the same Wi-Fi as {arg0}, on again if it drops", name)
        else -> l10n("Connects to {arg0} over Bluetooth when it isn’t on this network. Files and screens move to a direct Wi-Fi link for a while", name)
    }, core.bleOn, first = first) { core.store.setFlag("ble", it); core.changed() }
}

@Composable
private fun Device(name: String, phone: Boolean, modifier: Modifier) {
    val k = if (LocalConfiguration.current.screenWidthDp >= 600) 1f else 0.72f // smaller drawings on a phone
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        if (phone) Box(Modifier.width((34 * k).dp).height((60 * k).dp).clip(RoundedCornerShape(8.dp)).border(3.dp, pal.text.copy(alpha = 0.85f), RoundedCornerShape(8.dp)))
        else Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Box(Modifier.width((84 * k).dp).height((54 * k).dp).clip(RoundedCornerShape(6.dp)).border(3.dp, pal.text.copy(alpha = 0.85f), RoundedCornerShape(6.dp)))
            Box(Modifier.padding(top = 3.dp).width((104 * k).dp).height(5.dp).clip(RoundedCornerShape(bottomStart = 6.dp, bottomEnd = 6.dp)).background(pal.text.copy(alpha = 0.85f)))
        }
        Text(name, fontWeight = FontWeight.SemiBold, color = pal.text, fontSize = 13.sp, maxLines = 2, lineHeight = 16.sp, textAlign = TextAlign.Center, overflow = TextOverflow.Ellipsis,
            softWrap = name.contains(' '), modifier = Modifier.padding(top = 8.dp, start = 2.dp, end = 2.dp))
    }
}

// ---- Wi-Fi Direct ----

// Over Bluetooth, a page that needs Wi-Fi says so and offers the way there (the Overview's
// Connect with Wi-Fi Direct): the page itself stays as it is.
@Composable
private fun WifiGate(core: Core, what: String) {
    if (core.host == null || !core.link.ble) return
    val n = core.net
    val moving = n.state in listOf("asking", "hosting", "joining")
    Note(
        when {
            moving -> l10n("{arg0} is only available over Wi-Fi Direct. Connecting…", l10n(what))
            n.state == "failed" -> l10n("{arg0} is only available over Wi-Fi Direct.", l10n(what)) + " " + n.error.ifEmpty { l10n("Wi-Fi Direct didn’t come up") }
            else -> l10n("{arg0} is only available over Wi-Fi Direct (or the same Wi-Fi network): you’re connected over Bluetooth.", l10n(what))
        },
        "warn",
    )
    if (!moving) Row(Modifier.padding(bottom = 14.dp)) {
        Primary(if (n.state == "failed") "Try again" else "Connect with Wi-Fi Direct") { core.net.need("user"); core.changed() }
    }
}

// ---- Calls, Messages, Photos, File access (on the computer, from this phone: Hub.kt) ----

// The top of each: the switch (the computer keeps it), and what's missing here, with Allow.
@Composable
private fun HubHead(core: Core, v: Int, what: String, title: String, desc: String): Boolean {
    @Suppress("UNUSED_EXPRESSION") v // redraw on every Core change (Compose skips unread parameters)
    val hub = core.hub
    val name = them(core)
    val perm = hub.perm(what)
    val on = hub.on(what)
    PageHead(title, desc, if (core.host != null && hub.peer && perm != "none") on else null) {
        hub.set(what, it)
        if (it && perm != "ok") hub.askHere(what)
    }
    if (core.host == null) { NotConnected(core, v); return false }
    if (!hub.peer) { Note(l10n("DuoDesk on {arg0} needs to be up to date for {arg1}.", name, l10n(title)), "warn"); return false }
    when {
        perm == "none" && what == "files" -> Note(l10n("File access needs Android 11 or later. Mount on {arg0} works through ADB instead.", name), "warn")
        perm == "none" -> Note(l10n("{arg0} needs DuoDesk with notifications: Android doesn’t let downloaded apps read texts. {arg1} installs it once wireless debugging is set up (its Phone page › Install). Your settings and pairing stay.", title, name), "warn")
        !on -> Note(l10n("Off. Switch it on here or on {arg0}.", name))
        perm == "ask" -> {
            Note(
                when (what) {
                    "files" -> l10n("Allow All files access, so {arg0} can browse this phone’s storage. DuoDesk reads and writes the files itself: no ADB.", name)
                    "media" -> l10n("Allow photos and videos, so {arg0} can show them.", name)
                    else -> l10n("Allow what {arg0} needs: {arg1} permissions, asked for once.", title, Hub.wanted(what).size)
                },
                "warn",
            )
            Row(Modifier.padding(bottom = 14.dp)) { Primary("Allow") { hub.askHere(what) } }
        }
        perm == "partial" -> {
            Note(if (what == "media") l10n("Only the photos you chose show on {arg0}.", name) else l10n("Some of {arg0} needs more: allow the rest to use all of it.", title))
            Row(Modifier.padding(bottom = 14.dp)) { Secondary("Allow more") { hub.askHere(what) } }
        }
        else -> Note(l10n("On: {arg0} from this phone on {arg1}.", title, name))
    }
    return on && perm != "none"
}

@Composable
private fun CallsPage(core: Core, v: Int) {
    val name = them(core)
    if (!HubHead(core, v, "calls", "Calls", l10n("Answer, make and end this phone’s calls on {arg0}.", them(core)))) return
    MacCard("On $name") {
        MacRow("Answer and decline", l10n("A window on {arg0} when this phone rings", name), first = true)
        MacRow("Make calls", l10n("The number pad, contacts and recent calls on {arg0}’s Calls page", name))
    }
    // The computer as this phone's headset: paired over classic Bluetooth by the person, in Bluetooth
    // settings (TwinDesk doesn't pair them itself). Forget at the bottom.
    val hub = core.hub
    if (hub.btAudio) MacCard("Sound on $name") {
        val bt = hub.btState()
        val allowed = bt.optBoolean("allowed", true)
        val bonded = bt.optBoolean("bonded")
        MacRow(
            "Bluetooth",
            when {
                !allowed -> l10n("Allow Nearby devices so DuoDesk sees this phone’s pairing with {arg0}", name)
                !bt.optBoolean("radio", true) -> l10n("Bluetooth is off on this phone")
                bt.optBoolean("bonding") -> l10n("Pairing… Confirm the code here and on {arg0}", name)
                bt.optBoolean("forget") -> l10n("Forget {arg0} in Bluetooth settings here (Android keeps the old pairing for itself), then pair them again there", name)
                bonded -> l10n("Paired with {arg0}: calls can play there", name)
                bt.optBoolean("le") -> l10n("Paired over Bluetooth LE only, which can’t carry a call: Forget, then pair them again in Bluetooth settings")
                !hub.btKnown -> "Waiting for $name…"
                else -> l10n("Not paired with {arg0} over classic Bluetooth: pair them in Bluetooth settings (here: Pair new device, or Add device on {arg0}). DuoDesk connects once they are", name)
            },
            first = true,
        ) {
            if (!allowed) Primary("Allow") { hub.askHere("bt") }
            else if (hub.btKnown && !bonded && !bt.optBoolean("bonding")) Secondary("Open Bluetooth settings") { hub.btSettings() }
        }
        var sure by remember { mutableStateOf(false) }
        MacRow("Forget", "This phone and $name forget each other, over classic Bluetooth and LE; Bluetooth settings open to pair them again") {
            TextButton(onClick = { if (sure) { sure = false; hub.forgetBt() } else { sure = true } }) { Text(if (sure) "Forget?" else "Forget", color = pal.bad) }
        }
    }
}

@Composable
private fun MessagesPage(core: Core, v: Int) {
    val name = them(core)
    if (!HubHead(core, v, "messages", "Messages", l10n("Read and send this phone’s texts on {arg0}.", them(core)))) return
    MacCard("On $name") {
        MacRow("Conversations", l10n("Texts and MMS pictures on {arg0}’s Messages page", name), first = true)
        MacRow("New texts", l10n("Counted on the Messages tab on {arg0}", name))
    }
}

@Composable
private fun PhotosPage(core: Core, v: Int) {
    val name = them(core)
    WifiGate(core, "Photos on $name")
    if (!HubHead(core, v, "media", "Photos", l10n("See this phone’s photos and videos on {arg0} and copy them there.", them(core)))) return
    MacCard("On $name") {
        MacRow("Photos, videos and screenshots", l10n("Newest first on {arg0}’s Photos page", name), first = true)
        MacRow("Save", l10n("Copies go to {arg0}’s Downloads", name))
    }
}

@Composable
private fun FileAccessPage(core: Core, v: Int) {
    val name = them(core)
    WifiGate(core, "Phone Files on $name")
    if (HubHead(core, v, "files", "File access", l10n("Browse this phone’s storage on {arg0}, and copy files both ways.", them(core)))) MacCard("On $name") {
        MacRow("Phone Files", l10n("Folders, Save to {arg0}, Upload, New folder, Rename, Delete", name), first = true)
        MacRow("No ADB", l10n("DuoDesk reads and writes the files itself with All files access. Mount on {arg0} is the ADB way", name))
        MacRow("Where", l10n("On USB, Wi-Fi or Wi-Fi Direct. Over Bluetooth {arg0} says so, with Connect with Wi-Fi Direct", name))
    }
    if (core.host != null) SharedFolders(core, v)
}

// Shared folders, both ways (FolderShare.kt): this phone's in the computer's file manager, the
// computer's in the Files app here.
@Composable
private fun SharedFolders(core: Core, v: Int) {
    @Suppress("UNUSED_EXPRESSION") v // redraw on every Core change (Compose skips unread parameters)
    val ctx = LocalContext.current
    val sh = core.share
    val name = them(core)
    val pick = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri -> if (uri != null) sh.choose(uri) }
    val ble = core.link.ble
    MacCard("Shared folders") {
        SwitchRow(
            "Share a folder with $name",
            when {
                !sh.allowed -> l10n("Needs All files access (above)")
                ble && sh.on -> l10n("{arg0}: {arg1} opens it over Wi-Fi Direct", sh.shown(), name)
                sh.error.isNotEmpty() -> "Couldn’t share: ${sh.error}"
                sh.on && sh.serving -> l10n("{arg0}: open on {arg1} (Phone Files › Shared folders)", sh.shown(), name)
                else -> sh.shown()
            },
            sh.on, first = true,
        ) {
            sh.setOn(it)
            if (it && !sh.allowed) core.hub.askHere("files")
        }
        MacRow("Folder", sh.shown()) { Secondary("Choose…") { pick.launch(null) } }
        val pc = sh.pc
        MacRow(
            "$name’s shared folder",
            when {
                ble && sh.opening -> l10n("Connecting with Wi-Fi Direct…")
                ble && sh.pcServe -> l10n("Open connects with Wi-Fi Direct")
                pc != null -> "“${pc.name}” in the Files app and every app’s file picker"
                sh.pcServe -> "Opening…"
                else -> l10n("Off: switch it on to see a folder of {arg0} in the Files app", name)
            },
        ) {
            if (pc != null) Primary("Open") { openPcShare(ctx) }
            else if (ble && sh.pcServe && !sh.opening) Primary("Open") { sh.openOverWifi() }
            MacSwitch(sh.pcServe, { sh.setPcServe(it) })
        }
    }
}

// The Files app at the computer's shared folder (its root; else the system's file picker there).
fun openPcShare(ctx: android.content.Context) {
    val root = android.provider.DocumentsContract.buildRootUri(PcShareProvider.authority(ctx), PcShareProvider.ROOT)
    val doc = android.provider.DocumentsContract.buildDocumentUri(PcShareProvider.authority(ctx), "/")
    val tries = listOf(
        Intent(Intent.ACTION_VIEW).setDataAndType(root, "vnd.android.document/root"),
        Intent(Intent.ACTION_VIEW).setDataAndType(doc, android.provider.DocumentsContract.Document.MIME_TYPE_DIR),
        Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("*/*").putExtra(android.provider.DocumentsContract.EXTRA_INITIAL_URI, doc),
    )
    for (i in tries) if (runCatching { ctx.startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_GRANT_READ_URI_PERMISSION)) }.isSuccess) return
}

// ---- Screen ----

// This device's camera on the computer (its Camera tab: phoneview.js openCamera, over wireless
// debugging): its picture in TwinDesk there, and with Virtual camera on there, a camera every app
// there can pick ("DuoDesk Camera").
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun CameraPage(core: Core, v: Int) {
    @Suppress("UNUSED_EXPRESSION") v // redraw on every Core change (Compose skips unread parameters)
    val host = core.host
    val adb = core.adb
    val cam = adb.camera
    val name = them(core)
    val canShow = adb.paired || adb.known
    var facing by rememberSaveable { mutableStateOf("back") }
    val shown = if (cam.on) cam.facing ?: facing else facing
    PageHead(
        "Camera",
        l10n("This device’s camera on {arg0}: in DuoDesk there, and as a camera its apps can pick.", name),
        master = if (host != null && (canShow || cam.on)) cam.on else null,
        onMaster = { adb.cameraOnComputer(it, facing) },
    )
    if (host == null) return NotConnected(core, v)
    MacCard("This camera on $name") {
        MacRow(
            "Camera",
            if (cam.on) "Switching takes a moment" else l10n("The one it starts with"),
            first = true,
        ) {
            SingleChoiceSegmentedButtonRow {
                val sides = listOf("back" to "Back", "front" to "Front")
                sides.forEachIndexed { i, (f, label) ->
                    SegmentedButton(
                        selected = shown == f,
                        onClick = { facing = f; if (cam.on) adb.cameraOnComputer(true, f) },
                        shape = SegmentedButtonDefaults.itemShape(i, sides.size),
                    ) { Text(label) }
                }
            }
        }
        MacRow(
            "On $name",
            when {
                !canShow -> l10n("Needs wireless debugging: set it up from Overview")
                cam.error.isNotEmpty() -> "It stopped: ${cam.error}"
                cam.on && cam.virtual -> l10n("Running as “DuoDesk Camera”: in Zoom, Teams or the browser there, choose only that one")
                cam.on -> l10n("In DuoDesk’s Camera page there. Its Virtual camera makes it a camera other apps can pick")
                else -> "Off"
            },
        )
    }
    Note(
        if (cam.virtual) l10n("{arg0}’s Virtual camera is on: apps there see this camera as “DuoDesk Camera”.", name)
        else l10n("Turn on Virtual camera in DuoDesk’s Camera page on {arg0} to use this camera as a real camera in its apps (Zoom, Teams, the browser…).", name),
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ScreenPage(core: Core, v: Int) {
    @Suppress("UNUSED_EXPRESSION") v // redraw on every Core change (Compose skips unread parameters)
    val host = core.host
    val s = core.screen
    val ctx = LocalContext.current
    val name = them(core)
    PageHead("Screen", l10n("Use this device as a screen for {arg0}: its own screen (Mirror), or a second one (Extend).", name))
    if (host == null) return NotConnected(core, v)
    // The other way round: this device's screen in a window on the computer, over wireless debugging.
    // Paired now or before: the computer brings it back by itself (on Bluetooth, onto Wi-Fi first).
    val adb = core.adb
    val canShow = adb.paired || adb.known
    MacCard("This screen on $name") {
        MacRow(
            l10n("Show this screen on {arg0}", name),
            when {
                !canShow -> l10n("Needs wireless debugging: set it up from Overview")
                adb.viewed -> l10n("This device’s windows are open on {arg0}. Close shuts them", name)
                else -> l10n("In a window there, with its mouse and keyboard")
            },
            first = true,
        ) {
            if (adb.viewed) Secondary("Close") { adb.showOnComputer(false) }
            PrimaryButton("Show", enabled = canShow) { adb.showOnComputer(true) }
        }
    }
    Note(
        when {
            !s.sharing -> l10n("{arg0} isn’t sharing its screen.", name)
            s.mode == "extend" -> l10n("{arg0} shares a second screen the size of this one (Extend).", name)
            else -> l10n("{arg0} shares its own screen (Mirror).", name)
        },
    )
    MacCard {
        MacRow(l10n("Show {arg0}’s screen", name), l10n("Full screen. Tap the handle at the top for Mirror, Extend and the keyboard"), first = true) {
            Primary("Open") { ctx.startActivity(Intent(ctx, ViewerActivity::class.java)) }
        }
        if (s.remote) MacRow("Mode", l10n("Extend makes {arg0} a second screen the size of this one", name)) {
            // A phone: Mirror and Extend across the row's width, under the label.
            SingleChoiceSegmentedButtonRow(if (LocalConfiguration.current.screenWidthDp < 600) Modifier.fillMaxWidth() else Modifier) {
                val modes = listOf("mirror" to "Mirror", "extend" to "Extend")
                modes.forEachIndexed { i, (m, label) ->
                    SegmentedButton(selected = s.sharing && s.mode == m, onClick = { s.control(share = true, mode = m) }, shape = SegmentedButtonDefaults.itemShape(i, modes.size)) { Text(label) }
                }
            }
        } else MacRow("Mode", l10n("{arg0} starts and switches its sharing itself", name))
        if (s.sharing && s.remote) MacRow("Sharing", "") { Secondary("Stop") { s.control(share = false) } }
    }
    MacCard("Touch") {
        val pad = core.store.flag("screen.touchpad", true)
        SwitchRow("Touchpad", "Slide to move the pointer; sliding never clicks. Off: the pointer goes where you touch", pad, first = true) { s.setOpt("screen.touchpad", it) }
        if (pad) {
            MacRow("Slide", "Move the pointer")
            MacRow("Tap", if (core.remote.tapClick) "Left click" else l10n("Nothing (Remote › Tap to click is off)"))
            MacRow("Hold", "Right click")
            MacRow("Two fingers", "Scroll")
        } else {
            MacRow("Tap", "Click")
            MacRow("Hold", "Right click")
            MacRow("Drag", "Drag (select, move windows)")
            MacRow("Two fingers", "Scroll")
        }
        if (!s.inputOn) MacRow("Input is off", l10n("{arg0} doesn’t take input from here (its Share screen › Receive input)", name))
    }
    MacCard("Stylus") {
        SwitchRow("Pen", l10n("Pressure, tilt, the eraser and the side button, as a drawing tablet on {arg0}; your hand on the screen does nothing while the pen is near. Off: the stylus is a mouse", name), core.store.flag("screen.pen", true), first = true) { s.setOpt("screen.pen", it) }
    }
    MacCard("Playback") {
        SwitchRow(l10n("{arg0}’s sound with the screen", name), l10n("When {arg0} shares sound with its screen", name), core.store.flag("screen.sound", false), first = true) { s.setOpt("screen.sound", it) }
        SwitchRow("Smooth", l10n("Even motion, about one frame later. Off: each frame the moment it arrives"), core.store.flag("screen.smooth", false)) { s.setOpt("screen.smooth", it) }
    }
}

// ---- Cursor ----

@Composable
private fun CursorPage(core: Core, v: Int) {
    @Suppress("UNUSED_EXPRESSION") v // redraw on every Core change (Compose skips unread parameters)
    val host = core.host
    val name = them(core)
    val me = core.store.deviceName
    // Over Bluetooth (pair.sync "ble", the computer's kvm.js): off, nothing crosses while the session runs through Bluetooth.
    val paused = core.link.ble && core.sync.value("ble") == "false"
    val shared = core.kvm.linked && core.sync.get("cursor", "in") && !paused
    PageHead("Cursor", l10n("Move {arg0}’s pointer off the edge of its screen to use this device.", name), if (host != null) shared else null) {
        // Through Bluetooth, with cursor sharing on, the switch is Over Bluetooth: off there leaves it on for Wi-Fi.
        if (core.link.ble && core.kvm.linked && core.sync.get("cursor", "in")) core.sync.setValue("ble", it)
        else {
            if (it && !core.sync.get("cursor", "in")) core.sync.set("cursor", "in", true)
            if (it && core.link.ble) core.sync.setValue("ble", true)
            core.kvm.setLinked(it)
        }
    }
    if (host == null) return NotConnected(core, v)
    // Accessibility (chosen, or a session on Bluetooth): no wireless debugging needed, only the service.
    // ADB reached without wireless debugging (its TCP mode, on a direct Wi-Fi link) counts as there.
    val adbOn = core.adb.wifiDebugging || core.adb.paired
    val viaPhone = core.input.via == "phone" || (core.input.via == "auto" || core.link.ble) && !adbOn
    val adbMissing = !viaPhone && !adbOn
    Note(
        when {
            viaPhone && !core.input.supported -> l10n("This build of DuoDesk can’t use Accessibility: Android’s Play Protect blocks downloaded apps that can. ") +
                l10n("Use wireless debugging, or once it’s set up, {arg0} installs DuoDesk with notifications, which can (on {arg0}, Phone page › Install).", name)
            viaPhone && !core.input.on -> l10n("Allow DuoDesk in Accessibility, so {arg0}’s pointer can tap and type here.", name)
            adbMissing -> l10n("{arg0} moves the pointer here through wireless debugging, which is off. Or choose Accessibility below.", name)
            !core.pointer.allowed -> l10n("Allow “Show the pointer” in General › Setup to see {arg0}’s pointer here.", name)
            !core.kvm.linked -> l10n("Cursor sharing is off. Double-tap {arg0} on {arg1} to turn it on.", core.kvm.hotkey, name)
            paused -> l10n("Cursor sharing is off over Bluetooth. It comes back on Wi-Fi, or double-tap {arg0} on {arg1} to turn it on.", core.kvm.hotkey, name)
            else -> l10n("Push {arg0}’s pointer past its edge to come here. Double-tap {arg1} to take everything back.", name, core.kvm.hotkey)
        },
        if (adbMissing || viaPhone && !core.input.on || !core.pointer.allowed) "warn" else "info",
    )
    if (viaPhone && !core.input.supported) Row(Modifier.padding(bottom = 14.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        if (!adbOn) Primary("Turn on wireless debugging") { core.adb.turnOn() }
        if (core.adb.setupNeeded) Secondary("Set up") { Guide.open.value = true }
    }
    else if (viaPhone && !core.input.on) Row(Modifier.padding(bottom = 14.dp)) { Primary("Allow") { core.input.openSettings() } }
    else if (adbMissing || !viaPhone && core.adb.setupNeeded) Row(Modifier.padding(bottom = 14.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        if (adbMissing) Primary("Turn on wireless debugging") { core.adb.turnOn() }
        if (core.adb.setupNeeded) Secondary("Set up") { Guide.open.value = true }
    }
    MacCard {
        DirHead(name, false, me, true)
        SwitchRow(l10n("Use {arg0}’s mouse and keyboard on {arg1}", name, me), "Push the pointer past the edge", core.sync.get("cursor", "in"), first = true) { core.sync.set("cursor", "in", it) }
        MacRow("Through", when {
            core.input.via == "auto" && core.input.effective == "adb" -> l10n("Automatic: ADB, wireless debugging is on")
            core.input.via == "auto" -> l10n("Automatic: Accessibility until wireless debugging is on")
            core.input.via == "phone" -> l10n("Accessibility: DuoDesk taps and types itself, over Wi-Fi, Wi-Fi Direct or Bluetooth. No developer options")
            else -> l10n("ADB (wireless debugging): full control. Over Bluetooth without it, Accessibility")
        }) {
            SingleChoiceSegmentedButtonRow {
                val ways = listOf("adb" to "ADB", "phone" to "Accessibility")
                ways.forEachIndexed { i, (w, label) ->
                    SegmentedButton(selected = core.input.effective == w, onClick = { core.input.setVia(w); core.changed() }, shape = SegmentedButtonDefaults.itemShape(i, ways.size)) { Text(label, maxLines = 1) }
                }
            }
        }
    }
    MacCard(l10n("Where {arg0} is", name)) { LayoutPicker(me, name, core.kvm.macSide) { core.kvm.setMacSide(it) } }
    MacCard("Feel") {
        val speed = core.sync.value("speed").toFloatOrNull() ?: 1f
        MacRow("Pointer speed here", "", first = true) {
            MacSlider(speed, 0.25f..4f, 14, { "%.2f×".format(it) }) { v ->
                val steps = listOf(0.25f, 0.5f, 0.75f, 1f, 1.25f, 1.5f, 1.75f, 2f, 2.5f, 3f, 3.5f, 4f)
                val snapped = steps.minBy { kotlin.math.abs(it - v) }
                core.sync.setValue("speed", if (snapped % 1f == 0f) snapped.toInt() else snapped)
            }
        }
        SwitchRow("Reverse scrolling", "Scroll here the other way", core.sync.value("reverseScroll") == "true") { core.sync.setValue("reverseScroll", it) }
        MacRow("Right click", "Back")
        MacRow("Middle click", "Home")
    }
    MacCard("Not on the same network") {
        SwitchRow("Over Bluetooth", l10n("When {arg0} isn’t on this network and you’re connected through Bluetooth (slower). Off: nothing crosses until you’re on Wi-Fi again. The same on both", name),
            core.sync.value("ble") != "false", first = true) { core.sync.setValue("ble", it) }
    }
}

// ---- Keyboard ----

@Composable
private fun KeyboardPage(core: Core, v: Int) {
    @Suppress("UNUSED_EXPRESSION") v // redraw on every Core change (Compose skips unread parameters)
    val host = core.host
    val name = them(core)
    val me = core.store.deviceName
    val on = core.sync.value("keyboard") == "true"
    PageHead("Keyboard", "Type on whichever device the pointer is on.", if (host != null) on else null) { core.sync.setValue("keyboard", it) }
    if (host == null) return NotConnected(core, v)
    Note(if (on) l10n("{arg0}’s keyboard types here while its pointer is here.", name) else l10n("Keyboard sharing is off: only the pointer comes here."))
    MacCard("Hotkey") {
        MacRow(core.kvm.hotkey, l10n("Double-tap on {arg0} to turn cursor sharing on or off. Set it in DuoDesk on {arg0}", name), first = true)
    }
    MacCard {
        DirHead(name, false, me, true)
        MacRow("Shortcuts here", "⌘ works as Ctrl, so ⌘C copies and ⌘V pastes", first = true)
        MacRow("Typing", "Every key goes as a key, so any keyboard layout and the soft keyboard stay out of the way")
    }
    MacCard("In the screen view") {
        MacRow(l10n("{arg0}’s screen here", name), l10n("A keyboard on this device types on {arg0}. The Keyboard button opens the soft keyboard", name), first = true)
    }
}

// ---- Remote ----

// ReZume (Rezume.kt): the computer's tab or document here, this phone's tab or app there.
@Composable
private fun RezumePage(core: Core, v: Int) {
    @Suppress("UNUSED_EXPRESSION") v // redraw on every Core change (Compose skips unread parameters)
    val r = core.rezume
    val ctx = LocalContext.current
    val name = them(core)
    PageHead("ReZume", l10n("Like Handoff on Apple devices: go on with what you were doing. {arg0}’s page or document here, and this phone’s page or app on {arg0}.", name), r.on) { r.set("on", it) }
    if (!r.on) return Note(l10n("Off: nothing here is read or sent. Turned on, the page or app in front goes to {arg0}, and {arg0}’s comes here.", name))
    if (core.host == null) return NotConnected(core, v)
    val o = r.incoming
    if (o != null) MacCard(l10n("Continue from {arg0}", name)) {
        MacRow(o.title, if (o.kind == "web") (android.net.Uri.parse(o.url).host ?: o.url) else o.name, first = true, localizeLabel = false) {
            Primary("Open") { r.take(o, ctx) }
            Spacer(Modifier.width(8.dp))
            Secondary("Dismiss") { r.dismiss() }
        }
    }
    val p = r.peer
    Note(when {
        p == null -> l10n("{arg0} has no ReZume yet: update DuoDesk there.", name)
        !p.optBoolean("on") -> l10n("ReZume is off on {arg0}: turn it on there too.", name)
        InputService.running == null && core.adb.wifiDebugging -> "Ready. $name sees this phone’s apps through wireless debugging; for its pages too, turn on DuoDesk’s Accessibility."
        InputService.running == null -> l10n("{arg0}’s pages and documents come here. For this phone’s to go there, turn on DuoDesk’s Accessibility (or wireless debugging, for apps).", name)
        r.offered.isNotEmpty() -> "Offered to $name: ${r.offered}"
        else -> "Ready."
    }, if (p == null || !p.optBoolean("on")) "warn" else "info")
    if (r.message.isNotEmpty()) Note(r.message)
    if (InputService.running == null) MacCard {
        MacRow("Accessibility", l10n("Says which app is in front and reads a browser’s address bar, nothing else"), first = true) {
            Secondary("Open settings") { ctx.startActivity(Intent(android.provider.Settings.ACTION_ACCESSIBILITY_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
        }
    }
    MacCard("What goes") {
        SwitchRow("Web pages", l10n("The tab in front in Chrome, Firefox, Edge, Samsung Internet, Brave, Opera, Vivaldi or DuckDuckGo, and {arg0}’s here", name), r.opt("web"), first = true) { r.set("web", it) }
        SwitchRow("Documents", l10n("{arg0}’s document in front comes here and opens", name), r.opt("docs")) { r.set("docs", it) }
        SwitchRow("Apps", l10n("The app in front here opens on {arg0} in a window of its own (wireless debugging)", name), r.opt("apps")) { r.set("apps", it) }
    }
    MacCard("Which ways") {
        SwitchRow("Offer what’s in use here", l10n("{arg0} can go on with it", name), r.opt("send"), first = true) { r.set("send", it) }
        SwitchRow(l10n("Take {arg0}’s", name), l10n("What’s in use there shows here"), r.opt("receive")) { r.set("receive", it) }
        SwitchRow("Open what’s sent at once", l10n("Send to on {arg0} opens it here without asking (needs Display over other apps; else a notification)", name), r.opt("push")) { r.set("push", it) }
    }
    MacCard(l10n("Where {arg0}’s shows", name)) {
        SwitchRow("Notification", l10n("A quiet one, replaced by the next. Off: only on this page"), r.opt("notify"), first = true) { r.set("notify", it) }
    }
    Note(l10n("Share a link to “Open on computer” to open it on {arg0} now.", name))
}

@Composable
private fun RemotePage(core: Core, v: Int) {
    @Suppress("UNUSED_EXPRESSION") v // redraw on every Core change (Compose skips unread parameters)
    val r = core.remote
    val ctx = LocalContext.current
    val name = them(core)
    val me = core.store.deviceName
    PageHead("Remote", l10n("Use this device as {arg0}’s touchpad and keyboard, or as a gamepad.", name))
    if (core.host == null) {
        NotConnected(core, v)
        return BtPadCard(core) // works without TwinDesk on the computer
    }
    if (r.unsupported) Note(l10n("{arg0} doesn’t answer the remote: update DuoDesk there.", name), "warn")
    else if (r.allowed == false) Note(r.why.ifEmpty { l10n("{arg0} doesn’t take input from here. On {arg0}, turn on Remote in DuoDesk.", name) }, "warn")
    val open = { mode: String -> ctx.startActivity(Intent(ctx, RemoteActivity::class.java).putExtra("mode", mode)) }
    MacCard {
        MacRow("Touchpad and keyboard", l10n("Slide to move {arg0}’s pointer, tap to click, hold to right click, two fingers to scroll. Keys and media keys too", name), first = true) {
            Primary("Open") { open("pad") }
        }
        MacRow("Gamepad", "Held sideways, like a controller. The left stick is WASD, the right stick is the mouse; Keys in its top bar sets what each button presses") {
            Primary("Open") { open("gamepad") }
        }
    }
    MacCard("Touchpad") {
        MacRow("Pointer speed", l10n("Also the gamepad’s right stick and the Screen page’s touchpad"), first = true) {
            MacSlider(r.speed, 0.3f..3f, 0, { "%.1f×".format(java.util.Locale.ROOT, it) }) { r.setSpeed(it) }
        }
        SwitchRow("Tap to click", "A quick tap left-clicks; a slide never clicks. Off: only the click buttons click", r.tapClick) { r.setTapClick(it) }
        SwitchRow("Smooth", l10n("Even pointer motion on {arg0}, about a frame later. Off: each move the moment it arrives", name), r.smooth) { r.setSmooth(it) }
    }
    BtPadCard(core)
    Note(
        when {
            core.link.wired -> l10n("On the USB cable: the quickest way for games.")
            core.link.ble -> l10n("Through Bluetooth the pointer moves about 30 times a second. On Wi-Fi or a USB cable it’s quicker.")
            else -> l10n("Over Wi-Fi it’s as quick as the delay at the top of the app. For games, a USB cable is quickest.")
        },
    )
}

// As a Bluetooth gamepad (BtPad.kt): any computer, the Mac too, no driver and no TwinDesk there.
@Composable
private fun BtPadCard(core: Core) {
    val ctx = LocalContext.current
    val made = core.btPadMade
    val on = core.store.flag("remote.btpad", false)
    val pad = if (made || on) core.btPad else null
    LaunchedEffect(on) { if (on) core.btPad.start() }
    val findable = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { core.changed() }
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { got ->
        if (got.values.all { it }) { core.btPad.setOn(true); findable.launch(core.btPad.discoverableIntent()) }
        else ctx.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${ctx.packageName}")))
    }
    val state = pad?.state ?: "off"
    MacCard("As a Bluetooth gamepad") {
        SwitchRow("As a Bluetooth gamepad", l10n("A game controller for any computer over Bluetooth, the Mac too: no driver and no DuoDesk needed there. ") +
            "Games that take any controller (Steam, emulators); Xbox-only games on Windows want Real gamepad on the PC instead", on, first = true) { v ->
            if (!v) core.btPad.setOn(false)
            else if (!core.btPad.allowed()) ask.launch(BtPad.permissions())
            else { core.btPad.setOn(true); findable.launch(core.btPad.discoverableIntent()) }
        }
        if (on) {
            MacRow("Now", when (state) {
                "starting" -> "Starting…"
                "unavailable" -> pad?.message ?: ""
                "connected" -> l10n("Connected to {arg0}: open the gamepad", pad?.hostName)
                "ready" -> "Ready: waiting for a computer"
                else -> pad?.message?.ifEmpty { "Off" } ?: "Off"
            }) { if (state == "connected") Primary("Open") { ctx.startActivity(Intent(ctx, RemoteActivity::class.java).putExtra("mode", "gamepad")) } }
            if (state == "ready") {
                MacRow("Pair it once", "On the computer: Bluetooth settings › Add device (Windows: Bluetooth; Mac: System Settings › Bluetooth; Linux: Bluetooth › +), " +
                    "then pick “${core.store.deviceName}”. Afterwards it connects by itself while this is on") {
                    Secondary("Let computers find it") { findable.launch(core.btPad.discoverableIntent()) }
                }
            }
        }
    }
}

// ---- Clipboard ----

@Composable
private fun ClipboardPage(core: Core, v: Int) {
    @Suppress("UNUSED_EXPRESSION") v // redraw on every Core change (Compose skips unread parameters)
    val name = them(core)
    val me = core.store.deviceName
    val ctx = LocalContext.current
    PageHead("Clipboard", l10n("Copy on one, paste on the other."))
    if (core.host == null) NotConnected(core, v)
    MacCard {
        DirHead(name, false, me, true)
        SwitchRow(l10n("Copies on {arg0} land here", name), "At once", core.sync.get("clipboard", "in"), first = true) { core.sync.set("clipboard", "in", it) }
    }
    MacCard {
        DirHead(me, true, name, false)
        SwitchRow(l10n("Copies here go to {arg0}", name), l10n("While DuoDesk is open, or always with wireless debugging"), core.sync.get("clipboard", "out"), first = true) { core.sync.set("clipboard", "out", it) }
        if (core.host != null) MacRow("Send the clipboard now", l10n("Also: the Send clipboard tile in Quick Settings")) { Secondary("Send") { core.clip.sendCurrent(true) } }
    }
    // Pictures both ways, this device's screenshots among them (Clip.kt, Screenshots.kt). Finding
    // new screenshots needs photo access.
    val clip = core.clip
    val shots = core.shots
    val askPhotos = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (!granted && !shots.canRead) ctx.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${ctx.packageName}")))
        core.changed()
    }
    MacCard("Pictures") {
        SwitchRow("Pictures", l10n("Pictures and screenshots up to 10 MB, both ways, with Clipboard › Pictures on on {arg0} too. Not over Bluetooth", name), clip.picturesOn, first = true) { clip.setPictures(it); shots.watch() }
        if (clip.picturesOn && core.host != null && !clip.peerImages) MacRow(l10n("Off on {arg0}", name), l10n("Turn on Clipboard › Pictures there (an older version can’t: update DuoDesk)"))
        if (clip.picturesOn) {
            SwitchRow(l10n("Screenshots go to {arg0}", name), l10n("Each one taken here lands on {arg0}’s clipboard: paste it there", name), shots.on) { shots.setOn(it) }
            if (shots.on && !shots.canRead) MacRow("Allow photo access", l10n("DuoDesk looks only for new screenshots")) { Primary("Allow") { askPhotos.launch(shots.permission) } }
            if (shots.lastSent.isNotEmpty()) MacRow("Last screenshot sent", shots.lastSent)
        }
    }
    if (clip.history.isNotEmpty()) MacCard("Recent") {
        clip.history.toList().take(12).forEachIndexed { i, item ->
            // A picture of ours isn't kept here: only the computer's copy again.
            val again = item.dir == "in" || item.picture == null
            MacRow(item.text.replace('\n', ' ').take(120), (if (item.dir == "in") l10n("From {arg0}", name) else l10n("To {arg0}", name)) + if (again) l10n(" · tap to copy") else "", first = i == 0, onClick = if (again) ({ clip.copyAgain(item) }) else null, localizeLabel = false)
        }
    }
}

// ---- Notifications ----

@Composable
private fun NotificationsPage(core: Core, v: Int) {
    @Suppress("UNUSED_EXPRESSION") v // redraw on every Core change (Compose skips unread parameters)
    val name = them(core)
    val me = core.store.deviceName
    val ctx = LocalContext.current
    PageHead("Notifications", l10n("See each other’s notifications."))
    if (core.host == null) NotConnected(core, v)
    if (!core.notifs.supported) Note(
        l10n("This build of DuoDesk can’t read this device’s notifications: Android’s Play Protect blocks downloaded apps that can. ") +
            l10n("{arg0} installs DuoDesk with notifications for you once wireless debugging is set up: on {arg0}, Phone page › Install. Your settings and pairing stay.", name),
        "warn",
    )
    else if (!core.notifs.hasAccess) Note(l10n("Allow Notification access so this device’s notifications can go to {arg0}.", name), "warn")
    MacCard {
        DirHead(me, true, name, false)
        SwitchRow(l10n("Show this device’s notifications on {arg0}", name), l10n("{arg0} sent", core.notifs.sent), core.sync.get("notifs", "out"), first = true) { core.sync.set("notifs", "out", it) }
        SwitchRow("Hide the message text", l10n("Only the app and title go to {arg0}", name), core.store.flag("notifs.hideText", false)) { core.store.setFlag("notifs.hideText", it); core.changed() }
        if (core.notifs.supported && !core.notifs.hasAccess) MacRow("Notification access", "Needed to read them") { Primary("Allow") { ctx.startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)) } }
        if (!core.notifs.supported && !core.adb.paired) MacRow("Wireless debugging", l10n("Set it up first, then install from {arg0}", name)) { Primary("Guide") { Guide.open.value = true } }
    }
    MacCard {
        DirHead(name, false, me, true)
        SwitchRow(l10n("Show {arg0}’s notifications here", name), l10n("{arg0} shown", core.notifs.shown), core.sync.get("notifs", "in"), first = true) { core.sync.set("notifs", "in", it) }
    }
}

// ---- Files ----

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun FilesPage(core: Core, v: Int) {
    @Suppress("UNUSED_EXPRESSION") v // redraw on every Core change (Compose skips unread parameters)
    val host = core.host
    val ctx = LocalContext.current
    val name = them(core)
    val pick = rememberLauncherForActivityResult(ActivityResultContracts.GetMultipleContents()) { uris -> if (uris.isNotEmpty()) core.files.send(core.files.describe(uris), "send") }
    val pickCopy = rememberLauncherForActivityResult(ActivityResultContracts.GetMultipleContents()) { uris -> if (uris.isNotEmpty()) core.fclip.copy(core.files.describe(uris)) }
    PageHead("Files", l10n("Send files, copy and paste them, drag them across."))
    if (host == null) return NotConnected(core, v)

    core.fclip.incoming?.let { o ->
        MacCard(l10n("Copied on {arg0}", name)) {
            MacRow(if (o.names.size == 1) o.names[0] else "${o.names.size} items", FileClip.size(o.bytes), first = true, localizeLabel = false) {
                Primary("Copy") { core.fclip.fetch(o.id, save = false) }
                Secondary("Save") { core.fclip.fetch(o.id, save = true) }
            }
        }
    }

    MacCard(l10n("Send to {arg0}", name)) {
        MacRow("Send files", l10n("They land in {arg0}’s Downloads. From any app: Share › {arg0}", name), first = true) { Primary("Choose…") { pick.launch("*/*") } }
        MacRow("Copy files", l10n("Paste them on {arg0} with ⌃⌥V, where you want them", name)) { Secondary("Choose…") { pickCopy.launch("*/*") } }
        // Drag files here from another app (split screen or a floating window).
        var over by remember { mutableStateOf(false) }
        val target = remember {
            object : DragAndDropTarget {
                override fun onEntered(event: DragAndDropEvent) { over = true }
                override fun onExited(event: DragAndDropEvent) { over = false }
                override fun onEnded(event: DragAndDropEvent) { over = false }
                override fun onDrop(event: DragAndDropEvent): Boolean {
                    over = false
                    val e = event.toAndroidDragEvent()
                    (ctx as? android.app.Activity)?.requestDragAndDropPermissions(e)
                    val clip = e.clipData ?: return false
                    val uris = (0 until clip.itemCount).mapNotNull { clip.getItemAt(it).uri }
                    if (uris.isNotEmpty()) core.bg.execute { core.files.send(core.files.describe(uris), "send") }
                    else clip.getItemAt(0)?.text?.toString()?.let { core.clip.sendText(it) }
                    return true
                }
            }
        }
        Box(
            Modifier.padding(16.dp).fillMaxWidth().height(100.dp).clip(RoundedCornerShape(20.dp))
                .border(if (over) 2.dp else 1.dp, if (over) pal.accent else pal.line2, RoundedCornerShape(20.dp))
                .background(if (over) pal.accentSoft else Color.Transparent)
                .dragAndDropTarget(shouldStartDragAndDrop = { ev -> ev.mimeTypes().isNotEmpty() }, target = target),
            contentAlignment = Alignment.Center,
        ) { Text(if (over) l10n("Drop to send to {arg0}", name) else l10n("Drag files here to send them to {arg0}", name), color = pal.muted) }
    }
    MacCard(l10n("From {arg0}", name)) {
        MacRow("Drag across the edge", l10n("Files dragged onto this device land in Downloads › DuoDesk"), first = true)
        MacRow(l10n("⌃⌥C on {arg0}", name), l10n("This device offers to copy them to its clipboard or save them"))
        MacRow("Drop on the phone window", l10n("Files dropped on this device’s window on {arg0} come here", name))
    }

    val moving = core.files.sending.map { l10n("Sending {arg0}", it.name) to Files.pct(it.sent, it.bytes) } +
        core.files.receiving.map { l10n(if (it.count == 1) "Receiving {arg0} file" else "Receiving {arg0} files", it.count) to Files.pct(it.got, it.bytes) }
    if (moving.isNotEmpty() || core.fclip.status.isNotEmpty()) MacCard("Now") {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            for ((label, pct) in moving) {
                Text("$label · $pct%", color = pal.text)
                LinearProgressIndicator(progress = { pct / 100f }, modifier = Modifier.fillMaxWidth(), color = pal.accent, trackColor = pal.trackOff)
            }
            if (core.fclip.status.isNotEmpty()) Text(core.fclip.status, color = pal.muted)
        }
    }
    if (core.files.recent.isNotEmpty()) MacCard("Recent") {
        core.files.recent.take(10).forEachIndexed { i, r -> MacRow(r, "", first = i == 0, localizeLabel = false) }
        MacRow("Downloads", "") { Secondary("Show") { ctx.startActivity(Intent(android.app.DownloadManager.ACTION_VIEW_DOWNLOADS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) } }
    }
}

// ---- Sound ----

@Composable
private fun SoundPage(core: Core, v: Int) {
    @Suppress("UNUSED_EXPRESSION") v // redraw on every Core change (Compose skips unread parameters)
    val name = them(core)
    val me = core.store.deviceName
    PageHead("Sound", "Hear one on the other.")
    if (core.host == null) NotConnected(core, v)
    else WifiGate(core, "Sound")
    MacCard {
        DirHead(name, false, me, true)
        SwitchRow("Play $name’s sound here", if (core.macSound.playing) "Playing" else "", core.sync.get("audio", "in"), first = true) { core.sync.set("audio", "in", it) }
    }
    MacCard {
        DirHead(me, true, name, false)
        SwitchRow(l10n("Play this device’s sound on {arg0}", name), soundHint(core), core.sync.get("audio", "out"), first = true) { core.sync.set("audio", "out", it) }
        SoundStart(core)
    }
    Note(l10n("Sound that comes with the screen plays in the screen view (Screen › Playback)."))
}

// This device's sound there: through wireless debugging, else captured here (Sound.kt).
@Composable
private fun soundHint(core: Core) = when {
    core.sound.on -> l10n("Playing there (captured here: Stop in the notification)")
    core.sound.error.isNotEmpty() -> core.sound.error
    else -> l10n("Through wireless debugging, else DuoDesk captures it (Start, each time)")
}

// The computer is waiting for the capture: Start here, as in the notification.
@Composable
private fun SoundStart(core: Core) {
    val ctx = LocalContext.current
    if (core.sound.wanted && !core.sound.on) MacRow("Start the sound", l10n("Android asks to allow the capture")) { Primary("Start") { core.sound.start(ctx) } }
    else if (core.sound.on) MacRow("Captured sound", "Plays here too: only wireless debugging moves it off this phone") { Secondary("Stop") { core.sound.stop() } }
}

// ---- General ----

@Composable
private fun GeneralPage(core: Core, v: Int) {
    @Suppress("UNUSED_EXPRESSION") v // redraw on every Core change (Compose skips unread parameters)
    val ctx = LocalContext.current
    val name = them(core)
    var dev by remember { mutableStateOf(core.store.deviceName) }
    PageHead("General", "")
    LanguageCard()
    MacCard("This device") {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(l10n("Name"), color = pal.text, fontSize = 15.sp)
            Text(l10n("What your computers call it"), color = pal.muted, fontSize = 12.5.sp)
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(dev, { dev = it }, singleLine = true, modifier = Modifier.weight(1f),
                    textStyle = LocalTextStyle.current.copy(fontSize = 15.sp, color = pal.text), shape = RoundedCornerShape(14.dp))
                Secondary("Save") { core.store.setDeviceName(dev); core.changed() }
            }
        }
    }
    val pm = ctx.getSystemService(PowerManager::class.java)
    @Composable
    fun Setup(label: String, hint: String, done: Boolean, action: String, first: Boolean = false, onClick: () -> Unit) =
        MacRow(label, hint, first) { if (done) Pill("Allowed", "good") else Primary(action, onClick) }
    // Bluetooth and Wi-Fi Direct, for a computer not on this network.
    val nearbyPerms = (Ble.permissions() + BleServe.permissions() + Direct.permission()).distinct().toTypedArray()
    val nearbyAllowed = nearbyPerms.all { ctx.checkSelfPermission(it) == android.content.pm.PackageManager.PERMISSION_GRANTED }
    val askNearby = androidx.activity.compose.rememberLauncherForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.RequestMultiplePermissions(),
    ) { core.changed() }
    val askNotify = androidx.activity.compose.rememberLauncherForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.RequestPermission(),
    ) { core.changed() }
    // Every permission and feature in one place: each is asked for only when switched on elsewhere,
    // or here.
    MacCard("Allow") {
        if (Build.VERSION.SDK_INT >= 33) Setup("Notifications", l10n("Files arriving, invites from {arg0}, and DuoDesk staying connected", name),
            ctx.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == android.content.pm.PackageManager.PERMISSION_GRANTED, "Allow") {
            askNotify.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
        // Calls, Messages, Photos and Files on $name (Hub): what each needs, asked here too.
        for ((what, hint) in listOf(
            "calls" to l10n("Answer and make calls on {arg0}", name),
            "messages" to l10n("Read and send texts on {arg0}", name),
            "media" to l10n("Your photos and videos on {arg0}", name),
            "files" to l10n("This device’s storage and shared folders on {arg0}, no ADB", name),
        )) {
            val perm = core.hub.perm(what)
            if (perm == "none") MacRow(Hub.label(what), if (what == "files") "Needs Android 11 or later" else l10n("Needs DuoDesk with notifications ({arg0} installs it)", name))
            else Setup(Hub.label(what), if (perm == "partial") l10n("Some access is missing: {arg0}", hint) else hint, perm == "ok", "Allow") { core.hub.askHere(what) }
        }
        if (core.notifs.supported) Setup("Notification access", l10n("To show this device’s notifications on {arg0}", name), core.notifs.hasAccess, "Allow") {
            ctx.startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
        } else MacRow("Notification access", l10n("Comes with DuoDesk with notifications, which {arg0} installs (its Phone page)", name))
        Setup("Run in the background", l10n("So {arg0} can reach this device any time", name), pm.isIgnoringBatteryOptimizations(ctx.packageName), "Allow") {
            @Suppress("BatteryLife")
            ctx.startActivity(Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, Uri.parse("package:${ctx.packageName}")))
        }
        MacRow(
            "Wireless debugging",
            when {
                core.adb.paired -> l10n("Paired with {arg0}: this screen and sound there, its mouse and keyboard here", name)
                core.link.ble -> l10n("Only available over Wi-Fi: you’re connected over Bluetooth")
                core.adb.wifiDebugging && !core.adb.setupNeeded -> "Paired with $name, reconnecting…"
                core.adb.wifiDebugging -> l10n("On. Pair it with {arg0} once (the guide walks you through it)", name)
                else -> l10n("For this screen and sound on {arg0}, and its mouse and keyboard here", name)
            },
        ) {
            if (core.adb.paired) Pill("Paired", "good")
            else if (core.link.ble) Pill("Wi-Fi only", "muted")
            else {
                if (!core.adb.wifiDebugging) Secondary("Turn on") { core.adb.turnOn() }
                Primary("Guide") { Guide.open.value = true }
            }
        }
        // Off until switched on (Adb.autoOffEnabled): only what TwinDesk switched on goes off again.
        SwitchRow(
            l10n("Turn off wireless debugging when disconnected"),
            when {
                !core.adb.canEnable -> l10n("Once paired with {arg0}: off again 2 minutes after it disconnects, when DuoDesk switched it on", name)
                core.adb.autoOffEnabled -> "2 minutes after $name disconnects, when DuoDesk switched it on, and on again as it connects. Switched on by you, it stays on"
                else -> l10n("Wireless debugging stays on after {arg0} disconnects", name)
            },
            core.adb.autoOffEnabled, enabled = core.adb.canEnable,
        ) { core.adb.setAutoOff(it) }
        Setup("Nearby devices", l10n("Bluetooth and Wi-Fi Direct, for {arg0} when it isn’t on this network", name), nearbyAllowed, "Allow") {
            askNearby.launch(nearbyPerms)
        }
        if (core.input.supported) Setup("Mouse and keyboard", l10n("Accessibility: {arg0}’s cursor on this phone without wireless debugging, on any network. Only needed when ADB isn’t used", name), core.input.on, "Allow") { core.input.openSettings() }
        else MacRow("Mouse and keyboard", l10n("Through wireless debugging. Without it: comes with DuoDesk with notifications, which {arg0} installs (its Phone page)", name))
        Setup("Show the pointer", l10n("Draws {arg0}’s pointer over other apps", name), core.pointer.allowed, "Allow") {
            ctx.startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:${ctx.packageName}")))
        }
        if (Build.VERSION.SDK_INT >= 30) Setup("All files access", l10n("Your wallpaper on {arg0}, Files and shared folders", name), android.os.Environment.isExternalStorageManager(), "Allow") {
            ctx.startActivity(Intent(Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION, Uri.parse("package:${ctx.packageName}")))
        }
    }
    MacCard("Not on the same network") {
        BleSwitch(core, "Allow Nearby devices above", first = true)
        SwitchRow("Turn off Bluetooth on Wi-Fi connections", if (core.bleWifiOff) l10n("On the same Wi-Fi network as {arg0} (not Wi-Fi Direct), Bluetooth goes off until the connection ends", name)
            else "Bluetooth stays on beside the Wi-Fi, the way back if it drops", core.bleWifiOff) { core.store.setFlag("bleWifiOff", it); core.changed() }
        val n = core.net
        if (n.state != "idle") MacRow("Wi-Fi", when (n.state) {
            "asking", "hosting" -> l10n("Starting a direct Wi-Fi link…")
            "joining" -> "Joining $name’s Wi-Fi…"
            "joined" -> l10n("On a direct Wi-Fi link with {arg0}", name)
            "failed" -> n.error
            else -> ""
        })
    }
    if (core.hosts().isNotEmpty()) MacCard("Paired") {
        core.hosts().forEachIndexed { i, h ->
            MacRow(h.name, if (core.host?.id == h.id) (if (core.link.wired) "Connected over USB" else if (core.link.ble) "Connected over Bluetooth" else "Connected") else "Last address ${h.address}", first = i == 0, localizeLabel = false) {
                if (core.host?.id == h.id) Pill("Online", "good")
                TextButton(onClick = { core.forget(h.id) }) { Text(l10n("Forget"), color = pal.bad) }
            }
        }
    }
}

// ---- About ----

@Composable
private fun AboutPage(core: Core, v: Int) {
    @Suppress("UNUSED_EXPRESSION") v // redraw on every Core change (Compose skips unread parameters)
    Column(Modifier.fillMaxWidth().padding(top = 24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Logo(110)
        Text("DuoDesk", fontSize = 32.sp, fontWeight = FontWeight.Light, letterSpacing = (-0.8).sp, color = pal.text, modifier = Modifier.padding(top = 10.dp))
        Text(l10n("Version {arg0}", BuildConfig.VERSION_NAME), color = pal.muted)
        Text(l10n("Use your computer and this device as one desk."), color = pal.muted, modifier = Modifier.padding(top = 6.dp, bottom = 20.dp))
    }
    val ctx = LocalContext.current
    val open = { url: String -> ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
    val u = core.updates
    MacCard("Updates") {
        MacRow(
            "DuoDesk",
            when {
                u.checking -> "Checking…"
                u.error.isNotEmpty() -> "Couldn’t check: ${u.error}"
                u.available -> l10n("{arg0} is available. You have {arg1}. ", u.latest, u.current) + (u.download?.let { "Download ${it.name}" } ?: "Opens the release page")
                u.noReleases -> l10n("Version {arg0}. No releases published yet", u.current)
                u.checkedAt > 0 -> "Up to date · checked " + java.text.DateFormat.getTimeInstance(java.text.DateFormat.SHORT).format(java.util.Date(u.checkedAt))
                else -> l10n("Version {arg0}", u.current)
            },
            first = true,
        ) {
            if (u.available) Primary("Download") { u.open() }
            if (!u.checking) Secondary("Check now") { u.checkNow() }
        }
        SwitchRow("Check automatically", "Looks for new releases on GitHub every few hours", u.auto) { u.auto = it }
    }
    MacCard("Made by") {
        MacRow("0xCodez", "github.com/0xCodez", first = true) { Secondary("Profile") { open("https://github.com/0xCodez") } }
        MacRow("Website", "getduodesk.vercel.app") { Secondary("Open") { open("https://getduodesk.vercel.app") } }
        MacRow("Source code", "github.com/0xCodez/DuoDesk") { Secondary("GitHub") { open("https://github.com/0xCodez/DuoDesk") } }
        MacRow("Releases", "New versions for every platform") { Secondary("Open") { open(Updates.RELEASES) } }
        MacRow("Report a problem", "Open an issue on GitHub") { Secondary("Issues") { open("https://github.com/0xCodez/DuoDesk/issues") } }
    }
    MacCard("License") {
        MacRow("GNU General Public License v3", "Free and open source. © 2026 0xCodez. Includes code © 2026 Inuka Asith.", first = true) {
            Secondary("Read") { open("https://github.com/0xCodez/DuoDesk/blob/main/LICENSE") }
        }
        MacRow("Original source", "The GPL-3.0 code DuoDesk is built on, by Inuka Asith") { Secondary("Open") { open("https://github.com/InukaAsith/TwinDesk") } }
        MacRow("Screen, input and sound over wireless debugging", "scrcpy-server (Apache-2.0)")
        MacRow("Network", "OkHttp (Apache-2.0)")
        MacRow("Fonts", "Geist and Geist Mono (SIL OFL 1.1)")
    }
}
