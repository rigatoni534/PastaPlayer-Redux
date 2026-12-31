@file:OptIn(ExperimentalMaterial3ExpressiveApi::class, ExperimentalMaterial3Api::class)

package com.rigatoni534.pastaplayer.sync

import com.rigatoni534.pastaplayer.player.playingOnArtShape
import com.rigatoni534.pastaplayer.player.playingOnShape
import com.rigatoni534.pastaplayer.ui.rounded
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.Lifecycle
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Icon
import androidx.compose.material3.Switch
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.rigatoni534.pastaplayer.Device
import com.rigatoni534.pastaplayer.R
import com.rigatoni534.pastaplayer.music.AlbumArt
import com.rigatoni534.pastaplayer.music.ArtistNames
import com.rigatoni534.pastaplayer.music.LibraryState
import com.rigatoni534.pastaplayer.music.rememberLibrary
import com.rigatoni534.pastaplayer.playback.Output
import com.rigatoni534.pastaplayer.playback.Outputs
import com.rigatoni534.pastaplayer.playback.PlayerController
import com.rigatoni534.pastaplayer.playlists.NameDialog
import com.rigatoni534.pastaplayer.settings.Group
import com.rigatoni534.pastaplayer.settings.GroupPosition
import com.rigatoni534.pastaplayer.settings.SectionHeader
import com.rigatoni534.pastaplayer.settings.SettingSubtitle
import com.rigatoni534.pastaplayer.settings.SettingTitle
import com.rigatoni534.pastaplayer.settings.SwitchRow
import com.rigatoni534.pastaplayer.ui.glass.AlertDialog
import com.rigatoni534.pastaplayer.ui.glass.FilledTonalButton
import com.rigatoni534.pastaplayer.ui.glass.IconButton
import com.rigatoni534.pastaplayer.ui.glass.ModalBottomSheet
import com.rigatoni534.pastaplayer.ui.glass.OutlinedTextField
import com.rigatoni534.pastaplayer.ui.glass.RadioButton
import com.rigatoni534.pastaplayer.ui.glass.Surface
import com.rigatoni534.pastaplayer.ui.glass.TextButton
import kotlinx.coroutines.launch

internal fun kindIcon(kind: String) = when (kind) {
    "tv" -> R.drawable.ms_tv
    "pc" -> R.drawable.ms_computer
    else -> R.drawable.ms_smartphone
}

private fun position(i: Int, count: Int) = when {
    count == 1 -> GroupPosition.Single
    i == 0 -> GroupPosition.First
    i == count - 1 -> GroupPosition.Last
    else -> GroupPosition.Middle
}

/** Settings → Sync. */
internal fun LazyListScope.syncPage() {
    item { AskWhenOn() }
    item {
        SwitchRow(
            GroupPosition.Single, R.drawable.ms_sync, "Sync your devices",
            "Playlists, statistics and settings, the same on your phone, PC and TV. They talk straight to each other over your own Wi-Fi, " +
                "encrypted, with no account and nothing in between. Off, nothing listens and nothing is sent.",
            Sync.on, Sync::turn,
        )
    }
    if (!Sync.on) return
    item { Trouble() }
    item {
        SwitchRow(
            GroupPosition.Single, R.drawable.ms_speaker, "Sync group",
            "One Now Playing on every device that has this on: see and control the same song, and pick which of them play it, from the player's output button.",
            Group.on, Group::turn,
        )
    }
    if (Device.isPc) item {
        Group(GroupPosition.Single) {
            SettingTitle(R.drawable.ms_info, "If Windows asks")
            SettingSubtitle("Windows Firewall may ask whether PastaPlayer can use the network. Allow it on private networks, or your other devices can't reach this PC.")
        }
    }
    item { SectionHeader("This ${Device.name}") }
    item { ThisDevice() }
    item { SectionHeader("Your devices") }
    item { Paired() }
    item { SectionHeader("Pair another device") }
    item { PairAnother() }
    item { SectionHeader("What to sync") }
    items(Shared.entries.size) { i ->
        val what = Shared.entries[i]
        val (icon, about) = when (what) {
            Shared.Playlists -> R.drawable.ms_queue_music to "A song shows up wherever that device has it too"
            Shared.Statistics -> R.drawable.ms_bar_chart to "What you listen to on any of them, counted together"
            Shared.Settings -> R.drawable.ms_settings to "Themes, lyrics and the rest. Not the lyrics folder, which is different on each"
            Shared.Song -> R.drawable.ms_music_note to "See what's playing on the others, control it, and carry on with it somewhere else"
        }
        SwitchRow(position(i, Shared.entries.size), icon, what.label, about, what in Sync.wanted) { Sync.want(what, it) }
    }
    // Only the phone has to show something to lend its music from behind other apps.
    if (!Device.isPc && !Device.isTv && Shared.Song in Sync.wanted) item { SharingNotice() }
}

/** Whether there's a notification while another device uses this phone's music. */
@Composable
private fun SharingNotice() {
    val context = LocalContext.current
    var shown by remember { mutableStateOf(LendingService.notificationShown(context)) }
    // It's changed on one of Android's pages, so look again on the way back.
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { shown = LendingService.notificationShown(context) }
    SwitchRow(
        GroupPosition.Single, R.drawable.ms_info, "Sharing notification",
        "Shown while another device is using your music. To hide it, turn it off on the page this opens: your music is still shared.",
        shown,
    ) { LendingService.openNotificationSettings(context) }
}

/** From Android 17 on, using the network at home has to be allowed: asked as soon as sync goes on. */
@Composable
internal fun AskWhenOn() {
    val context = LocalContext.current
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { Sync.update() }
    LaunchedEffect(Sync.on) { if (Sync.on && !Nearby.allowed(context)) ask.launch(Nearby.permission) }
}

@Composable
internal fun Trouble() {
    val context = LocalContext.current
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { yes ->
        if (!yes) Toast.makeText(context, "Allow Nearby devices for PastaPlayer in Android's settings", Toast.LENGTH_LONG).show()
        Sync.update()
    }
    val trouble = Sync.trouble
    when {
        !Nearby.allowed(context) -> Group(GroupPosition.Single, onClick = { ask.launch(Nearby.permission) }) {
            SettingTitle(R.drawable.ms_lock, "Allow it to use your Wi-Fi")
            SettingSubtitle("Android asks before an app may talk to other devices at home. Tap to allow it")
        }
        trouble != null -> Group(GroupPosition.Single, onClick = { Sync.turn(false); Sync.turn(true) }) {
            SettingTitle(R.drawable.ms_info, "Sync isn't running")
            SettingSubtitle("$trouble. Tap to try again")
        }
    }
}

@Composable
private fun ThisDevice() {
    val name by Sync.node.name.collectAsState()
    var naming by remember { mutableStateOf(false) }
    val at = remember(Sync.running) { Sync.node.port?.let { p -> ownAddresses().map { if (p == SyncPort) it else "$it:$p" } }.orEmpty() }
    Group(GroupPosition.Single, onClick = { naming = true }) {
        SettingTitle(kindIcon(if (Device.isPc) "pc" else "phone"), name)
        SettingSubtitle(if (at.isEmpty()) "Tap to rename" else "Its address: ${at.joinToString(" or ")}. Tap to rename")
    }
    if (naming) NameDialog("Rename this ${Device.name}", name, "Rename", { naming = false }, Sync::rename)
}

private fun ago(at: Long): String = when (System.currentTimeMillis() - at) {
    in 0 until 60_000 -> "just now"
    in 60_000 until 3_600_000 -> "${(System.currentTimeMillis() - at) / 60_000} min ago"
    in 3_600_000 until 86_400_000 -> "${(System.currentTimeMillis() - at) / 3_600_000} h ago"
    else -> java.text.DateFormat.getDateInstance(java.text.DateFormat.MEDIUM).format(java.util.Date(at))
}

@Composable
internal fun Paired() {
    val peers by Sync.node.peers.collectAsState()
    val scope = rememberCoroutineScope()
    var leaving by remember { mutableStateOf<Peer?>(null) }
    if (peers.isEmpty()) Group(GroupPosition.Single) {
        SettingTitle(R.drawable.ms_devices, "None yet")
        SettingSubtitle("Turn sync on on your other device too, then pair them below. Once is enough")
    }
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        peers.forEachIndexed { i, p ->
            val now = Sync.around[p.id]
            Group(position(i, peers.size)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        SettingTitle(kindIcon(p.kind), p.name)
                        SettingSubtitle(
                            when {
                                now?.here == true -> "In sync, ${ago(p.synced)}"
                                now?.problem != null -> now.problem + if (p.synced > 0) ". Last synced ${ago(p.synced)}" else ""
                                p.synced > 0 -> "Last synced ${ago(p.synced)}"
                                else -> "Looking for it"
                            },
                        )
                    }
                    IconButton(onClick = { scope.launch { Sync.syncWith(p.id) } }) { Icon(painterResource(R.drawable.ms_sync), "Sync with ${p.name} now") }
                    Spacer(Modifier.width(6.dp))
                    IconButton(onClick = { leaving = p }) { Icon(painterResource(R.drawable.ms_close), "Unpair ${p.name}") }
                }
            }
        }
    }
    leaving?.let { p ->
        AlertDialog(
            onDismissRequest = { leaving = null },
            title = { Text("Unpair ${p.name}?") },
            text = { Text("The two stop syncing. What's already on them stays, and you can pair them again.") },
            confirmButton = {
                TextButton(onClick = {
                    leaving = null
                    scope.launch { Sync.node.unpair(p) }
                }) { Text("Unpair") }
            },
            dismissButton = { TextButton(onClick = { leaving = null }) { Text("Cancel") } },
        )
    }
}

@Composable
internal fun PairAnother() {
    var showing by remember { mutableStateOf(false) }
    /** The device to type a code for: its address and name, or an empty address to type that too. */
    var typing by remember { mutableStateOf<Pair<String, String>?>(null) }
    val found = Sync.nearby.values.sortedBy { it.name }
    val rows = found.size + 2
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        found.forEachIndexed { i, f ->
            Group(position(i, rows), onClick = { typing = f.address to f.name }) {
                SettingTitle(kindIcon(f.kind), f.name)
                SettingSubtitle("On this network. Tap to pair")
            }
        }
        Group(position(found.size, rows), onClick = { showing = true }) {
            SettingTitle(R.drawable.ms_visibility, "Show a code")
            SettingSubtitle("To type in on the other device")
        }
        Group(position(found.size + 1, rows), onClick = { typing = "" to "" }) {
            SettingTitle(R.drawable.ms_keyboard, "Type an address")
            SettingSubtitle("If a device doesn't show up here by itself. Its address is on its own Sync page")
        }
    }
    if (showing) CodeDialog { showing = false }
    typing?.let { (address, name) -> TypeCodeDialog(address, name) { typing = null } }
}

/** "482 913". */
fun spaced(code: String) = "${code.take(3)} ${code.drop(3)}"

/** Shows a code for as long as it's open. */
@Composable
private fun CodeDialog(onDismiss: () -> Unit) {
    val code by Sync.node.code.collectAsState()
    val before = remember { Sync.node.peers.value.map { it.id to it.synced } }
    val peers by Sync.node.peers.collectAsState()
    DisposableEffect(Unit) {
        Sync.node.openPairing()
        onDispose { Sync.node.closePairing() }
    }
    val new = peers.firstOrNull { p -> before.none { it.first == p.id } }
    val context = LocalContext.current
    LaunchedEffect(new) {
        if (new != null) {
            Toast.makeText(context, "Paired with ${new.name}", Toast.LENGTH_SHORT).show()
            onDismiss()
        }
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Type this on the other device") },
        text = {
            Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                val now = code
                if (now != null) Text(spaced(now), style = MaterialTheme.typography.displayMediumEmphasized, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary, textAlign = TextAlign.Center)
                Text(
                    if (now != null) "There: Settings → Sync → this ${Device.name}. The code works once, while this is open."
                    else "That code is used up: it was typed wrong too often, or a device just paired with it.",
                    Modifier.padding(top = 10.dp),
                )
            }
        },
        confirmButton = { if (code == null) TextButton(onClick = { Sync.node.openPairing() }) { Text("New code") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Close") } },
    )
}

@Composable
private fun TypeCodeDialog(knownAddress: String, name: String, onDismiss: () -> Unit) {
    var address by remember { mutableStateOf(knownAddress) }
    var code by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var problem by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()
    val focus = remember { FocusRequester() }
    val context = LocalContext.current
    LaunchedEffect(Unit) { runCatching { focus.requestFocus() } }
    val ready = !busy && address.isNotBlank() && code.count { it.isDigit() } == 6
    fun pair() {
        if (!ready) return
        busy = true
        problem = null
        scope.launch {
            try {
                val peer = Sync.node.pair(address, code)
                Toast.makeText(context, "Paired with ${peer.name}", Toast.LENGTH_SHORT).show()
                onDismiss()
            } catch (e: java.io.IOException) {
                problem = e.message
                code = ""
            } catch (_: org.json.JSONException) {
                problem = "That isn't PastaPlayer"
            } finally {
                busy = false
            }
        }
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (name.isEmpty()) "Pair a device" else "Pair with $name") },
        text = {
            Column {
                Text("On the other device: Settings → Sync → Show a code. (A TV shows one by itself.)")
                if (knownAddress.isEmpty()) OutlinedTextField(
                    value = address,
                    onValueChange = { address = it.take(80) },
                    modifier = Modifier.fillMaxWidth().padding(top = 14.dp).focusRequester(focus),
                    label = { Text("Address, like 192.168.1.20") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri, imeAction = ImeAction.Next),
                )
                OutlinedTextField(
                    value = code,
                    onValueChange = { t -> code = t.filter { it.isDigit() }.take(6) },
                    modifier = Modifier.fillMaxWidth().padding(top = 14.dp).then(if (knownAddress.isEmpty()) Modifier else Modifier.focusRequester(focus)),
                    label = { Text("Six-digit code") },
                    singleLine = true,
                    isError = problem != null,
                    supportingText = problem?.let { { Text(it) } },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ImeAction.Done),
                    keyboardActions = KeyboardActions(onDone = { pair() }),
                )
            }
        },
        confirmButton = { TextButton(onClick = ::pair, enabled = ready) { Text(if (busy) "Pairing…" else "Pair") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

// ---- In the player, and on Home ----

/** Paired devices that are there right now and have a song on. */
@Composable
private fun rememberElsewhere(): List<Pair<Peer, Around>> {
    if (!Sync.running || Shared.Song !in Sync.wanted) return emptyList()
    Sync.Look()
    val peers by Sync.node.peers.collectAsState()
    // A sync group's copies aren't listed, nor, in one, is the song that's already this device's Now Playing.
    return peers.mapNotNull { p -> Sync.around[p.id]?.takeIf { a -> a.here && a.playing?.let { !it.group || (it.holding && !Group.on) } == true }?.let { p to it } }
}

/** What's playing on another device, on Home: carry on with it here. */
@Composable
fun ElsewhereCards(modifier: Modifier = Modifier) {
    val elsewhere = rememberElsewhere().filter { it.second.playing?.playing == true || PlayerController.current == null }
    if (elsewhere.isEmpty()) return
    Column(modifier, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        for ((peer, now) in elsewhere) Surface(shape = playingOnShape(), color = MaterialTheme.colorScheme.surfaceContainer) { OnAnother(peer, now, Modifier.padding(14.dp)) }
    }
}

@Composable
private fun OnAnother(peer: Peer, now: Around, modifier: Modifier = Modifier) {
    val playing = now.playing ?: return
    val key = playing.song.key
    val song = (rememberLibrary() as? LibraryState.Ready)?.song(key)
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    Column(modifier) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            AlbumArt(song?.artUri, Modifier.size(52.dp), playingOnArtShape(), iconSize = 22.dp)
            Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(painterResource(kindIcon(peer.kind)), null, Modifier.size(16.dp), tint = MaterialTheme.colorScheme.primary)
                    Text(
                        (if (playing.playing) "Playing on " else "Paused on ") + peer.name, Modifier.padding(start = 6.dp),
                        style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary, maxLines = 1, overflow = TextOverflow.Ellipsis,
                    )
                }
                Text(key.title, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(ArtistNames.display(key.artist), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            IconButton(onClick = { Sync.control(peer, if (playing.playing) "pause" else "play") }) {
                Icon(painterResource(if (playing.playing) R.drawable.ms_pause_fill else R.drawable.ms_play_arrow_fill), if (playing.playing) "Pause it there" else "Play it there")
            }
            Spacer(Modifier.width(6.dp))
            IconButton(onClick = { Sync.control(peer, "next") }) { Icon(painterResource(R.drawable.ms_skip_next_fill), "Next song there") }
        }
        FilledTonalButton(
            onClick = { scope.launch { Sync.carryOnHere(peer)?.let { Toast.makeText(context, it, Toast.LENGTH_SHORT).show() } } },
            modifier = Modifier.fillMaxWidth().padding(top = 10.dp),
            enabled = song != null,
        ) { Text(if (song != null) "Carry on here" else "Not on this ${Device.name}") }
    }
}

/** Next to the sleep timer: where the sound comes out. */
@Composable
internal fun OutputChip(onClick: () -> Unit, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    LaunchedEffect(Unit) { Outputs.watch(context) }
    val chosen = Outputs.all.firstOrNull { it.id == Outputs.chosen }
    Box(modifier.clip(CircleShape).clickable(onClickLabel = "Where it plays", onClick = onClick).heightIn(min = 40.dp).padding(horizontal = 14.dp), contentAlignment = Alignment.Center) {
        Icon(
            painterResource(chosen?.kind?.icon ?: R.drawable.ms_speaker), "Where it plays", Modifier.size(18.dp),
            tint = if (chosen != null) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

/** Where it plays: this device's outputs, and the other devices it could go on on. */
@Composable
internal fun PlayOnSheet(onDismiss: () -> Unit) {
    val context = LocalContext.current
    LaunchedEffect(Unit) { Outputs.watch(context) }
    val scope = rememberCoroutineScope()
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 24.dp).padding(bottom = 24.dp).navigationBarsPadding()) {
            Text("Where it plays", style = MaterialTheme.typography.headlineSmallEmphasized)
            Spacer(Modifier.height(12.dp))
            Place(R.drawable.ms_auto_awesome, "Automatic", "Whatever your ${Device.name} is set to", Outputs.chosen == null) { Outputs.choose(null) }
            for (o in Outputs.all) Place(o.kind.icon, o.name, null, Outputs.chosen == o.id) { Outputs.choose(o.id) }
            TextButton(onClick = { Outputs.more(context) }, modifier = Modifier.padding(top = 4.dp)) {
                Icon(painterResource(Output.Kind.Bluetooth.icon), null, Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text(Outputs.moreLabel)
            }
            if (Sync.running && Shared.Song in Sync.wanted) {
                val elsewhere = rememberElsewhere()
                val peers by Sync.node.peers.collectAsState()
                val here = peers.filter { Sync.around[it.id]?.here == true }
                GroupChoices(here)
                if (here.isNotEmpty() && !Group.on) Text("Your other devices", Modifier.padding(top = 18.dp, bottom = 6.dp), style = MaterialTheme.typography.titleSmallEmphasized, color = MaterialTheme.colorScheme.primary)
                if (PlayerController.current != null && !Group.on) for (p in here) Place(kindIcon(p.kind), "Carry on on ${p.name}", "It goes on there, and pauses here", null) {
                    scope.launch {
                        val problem = Sync.carryOnThere(p)
                        if (problem != null) Toast.makeText(context, problem, Toast.LENGTH_SHORT).show() else onDismiss()
                    }
                }
                for ((peer, now) in elsewhere) OnAnother(peer, now, Modifier.padding(top = 14.dp))
            }
        }
    }
}

/** The sync group: the switch to be in it, and which of its devices sound. */
@Composable
private fun GroupChoices(here: List<Peer>) {
    Text("Sync group", Modifier.padding(top = 18.dp, bottom = 6.dp), style = MaterialTheme.typography.titleSmallEmphasized, color = MaterialTheme.colorScheme.primary)
    Row(
        Modifier.fillMaxWidth().clip(rounded(20.dp)).clickable(role = Role.Switch) { Group.turn(!Group.on) }.padding(horizontal = 8.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(painterResource(R.drawable.ms_sync), null, Modifier.size(24.dp), tint = if (Group.on) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant)
        Column(Modifier.weight(1f).padding(horizontal = 14.dp)) {
            Text("One Now Playing", style = MaterialTheme.typography.titleMedium)
            Text("Turn this on on each device that should share it", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Switch(Group.on, onCheckedChange = null)
    }
    if (!Group.on) return
    val devices = listOf(Sync.node.id to "This ${Device.name}") + here.map { it.id to it.name }
    val all = devices.map { it.first }.toSet()
    fun choose(ids: Set<String>) {
        if (ids.isNotEmpty()) Group.choose(if (ids.containsAll(all)) null else ids)
    }
    Text("Play on", Modifier.padding(start = 8.dp, top = 8.dp), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
    Place(R.drawable.ms_speaker, "All of them", null, Group.outputs == null) { Group.choose(null) }
    for ((id, name) in devices) {
        val picked = Group.outputs?.let { id in it } != false
        Row(
            Modifier.fillMaxWidth().clip(rounded(20.dp)).clickable(role = Role.Checkbox) { val now = Group.outputs ?: all; choose(if (picked) now - id else now + id) }
                .padding(start = 8.dp, end = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Checkbox(picked, onCheckedChange = null)
            Text(name, Modifier.weight(1f).padding(horizontal = 14.dp), style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
            TextButton(onClick = { choose(setOf(id)) }) { Text("Only") }
        }
    }
    Row(Modifier.fillMaxWidth().padding(start = 8.dp, end = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text("This ${Device.name}'s timing", style = MaterialTheme.typography.titleMedium)
            Text("If it sounds behind the others, go up", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        TextButton(onClick = { Group.setTiming(Group.timingMs - 25) }) { Text("−") }
        Text("${if (Group.timingMs > 0) "+" else ""}${Group.timingMs} ms", style = MaterialTheme.typography.labelLarge)
        TextButton(onClick = { Group.setTiming(Group.timingMs + 25) }) { Text("+") }
    }
}

/** [selected] is null for something to do rather than to pick. */
@Composable
private fun Place(icon: Int, name: String, about: String?, selected: Boolean?, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clip(rounded(20.dp)).clickable(role = if (selected != null) Role.RadioButton else Role.Button, onClick = onClick).padding(horizontal = 8.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(painterResource(icon), null, Modifier.size(24.dp), tint = if (selected == true) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant)
        Column(Modifier.weight(1f).padding(horizontal = 14.dp)) {
            Text(name, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (about != null) Text(about, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        if (selected != null) RadioButton(selected, null)
    }
}
