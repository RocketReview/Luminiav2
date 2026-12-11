@file:OptIn(androidx.media3.common.util.UnstableApi::class)

package com.luminia.app

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import coil.ImageLoader
import coil.compose.AsyncImage
import coil.decode.GifDecoder
import coil.decode.ImageDecoderDecoder
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.UUID

private val Ink = Color(0xFF07070D)

val Accents = listOf(
    "Violet" to Color(0xFF8B5CF6),
    "Rose" to Color(0xFFF43F5E),
    "Ocean" to Color(0xFF38BDF8),
    "Mint" to Color(0xFF34D399),
    "Amber" to Color(0xFFFBBF24),
    "Pink" to Color(0xFFEC4899)
)

private fun Modifier.glass(radius: Int = 20) =
    this.clip(RoundedCornerShape(radius.dp)).background(Color.White.copy(alpha = 0.08f))

private fun fmt(ms: Long): String {
    val s = ms / 1000
    return "%d:%02d".format(s / 60, s % 60)
}

// =====================================================================================
//  ROOT
// =====================================================================================
@Composable
fun LuminiaApp() {
    val ctx = LocalContext.current
    val store = remember { Store(ctx) }
    val state = remember { PlayerState(PlayerHub.player) }

    var tab by remember { mutableIntStateOf(0) }
    var playlists by remember { mutableStateOf(store.loadPlaylists()) }
    var openPlaylistId by remember { mutableStateOf<String?>(null) }
    var showNow by remember { mutableStateOf(false) }
    var showAdd by remember { mutableStateOf(false) }

    var bgUri by remember { mutableStateOf(store.bgUri) }
    var bgType by remember { mutableStateOf(store.bgType) }
    var dim by remember { mutableFloatStateOf(store.dim) }
    var accentIdx by remember { mutableIntStateOf(store.accent) }
    val accent = Accents[accentIdx].second

    // keep the seek bar moving
    LaunchedEffect(Unit) { while (true) { state.refresh(); delay(500) } }

    // permissions + library scan
    val perms = remember {
        if (Build.VERSION.SDK_INT >= 33)
            arrayOf(Manifest.permission.READ_MEDIA_AUDIO, Manifest.permission.POST_NOTIFICATIONS)
        else arrayOf(Manifest.permission.READ_EXTERNAL_STORAGE)
    }
    var hasPerm by remember {
        mutableStateOf(ContextCompat.checkSelfPermission(ctx, perms[0]) == PackageManager.PERMISSION_GRANTED)
    }
    val permLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        hasPerm = it[perms[0]] == true
    }
    var songs by remember { mutableStateOf(emptyList<Song>()) }
    LaunchedEffect(hasPerm) {
        if (hasPerm) songs = withContext(Dispatchers.IO) { Library.scan(ctx) }
    }

    // background picker (photo / gif / video)
    val bgPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            runCatching {
                ctx.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            val type = if ((ctx.contentResolver.getType(uri) ?: "").startsWith("video")) "video" else "image"
            bgUri = uri.toString(); bgType = type
            store.bgUri = bgUri; store.bgType = type
        }
    }

    CompositionLocalProvider(LocalContentColor provides Color.White) {
        MaterialTheme(colorScheme = darkColorScheme(primary = accent, background = Ink, surface = Ink)) {
            Box(Modifier.fillMaxSize().background(Ink)) {
                Background(bgUri, bgType, accent)
                Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = dim)))

                Scaffold(
                    containerColor = Color.Transparent,
                    contentColor = Color.White,
                    bottomBar = {
                        Column {
                            if (state.current != null) MiniPlayer(state, accent) { showNow = true }
                            NavBar(tab, accent) { tab = it; openPlaylistId = null }
                        }
                    }
                ) { pad ->
                    Box(Modifier.padding(pad)) {
                        when (tab) {
                            0 -> HomeScreen(songs, hasPerm, state, accent) { permLauncher.launch(perms) }
                            1 -> {
                                val open = playlists.firstOrNull { it.id == openPlaylistId }
                                if (open != null) PlaylistDetail(open, accent) { openPlaylistId = null }
                                else PlaylistsScreen(
                                    playlists, accent,
                                    onOpen = { openPlaylistId = it.id },
                                    onAdd = { showAdd = true },
                                    onDelete = { p ->
                                        playlists = playlists - p
                                        store.savePlaylists(playlists)
                                    }
                                )
                            }
                            else -> SettingsScreen(
                                accentIdx = accentIdx, dim = dim, hasCustomBg = bgUri != null,
                                onPick = { bgPicker.launch(arrayOf("image/*", "video/*")) },
                                onRemove = { bgUri = null; bgType = "none"; store.bgUri = null; store.bgType = "none" },
                                onDim = { dim = it; store.dim = it },
                                onAccent = { accentIdx = it; store.accent = it }
                            )
                        }
                    }
                }

                AnimatedVisibility(
                    visible = showNow,
                    enter = slideInVertically { it },
                    exit = slideOutVertically { it }
                ) { NowPlaying(state, accent) { showNow = false } }
            }

            if (showAdd) AddPlaylistDialog(
                onDismiss = { showAdd = false },
                onCreate = { p ->
                    playlists = playlists + p
                    store.savePlaylists(playlists)
                }
            )
        }
    }

    BackHandler(showNow) { showNow = false }
    BackHandler(!showNow && openPlaylistId != null) { openPlaylistId = null }
}

// =====================================================================================
//  BACKGROUNDS
// =====================================================================================
@Composable
private fun Background(uri: String?, type: String, accent: Color) {
    when {
        uri != null && type == "image" -> {
            val ctx = LocalContext.current
            val loader = remember {
                ImageLoader.Builder(ctx).components {
                    if (Build.VERSION.SDK_INT >= 28) add(ImageDecoderDecoder.Factory()) else add(GifDecoder.Factory())
                }.build()
            }
            AsyncImage(
                model = Uri.parse(uri), imageLoader = loader, contentDescription = null,
                contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize()
            )
        }
        uri != null && type == "video" -> VideoBackground(Uri.parse(uri))
        else -> Aurora(accent)
    }
}

@Composable
private fun VideoBackground(uri: Uri) {
    val ctx = LocalContext.current
    val bg = remember(uri) {
        ExoPlayer.Builder(ctx).build().apply {
            volume = 0f
            repeatMode = Player.REPEAT_MODE_ALL
            setMediaItem(MediaItem.fromUri(uri))
            prepare()
            playWhenReady = true
        }
    }
    DisposableEffect(bg) { onDispose { bg.release() } }
    AndroidView(
        factory = {
            PlayerView(it).apply {
                useController = false
                resizeMode = AspectRatioFrameLayout.RESIZE_MODE_ZOOM
                player = bg
            }
        },
        modifier = Modifier.fillMaxSize()
    )
}

/** Default animated background: slow drifting colour glows. */
@Composable
private fun Aurora(accent: Color) {
    val t = rememberInfiniteTransition(label = "aurora")
    val p by t.animateFloat(
        0f, 1f,
        infiniteRepeatable(tween(16000, easing = LinearEasing), RepeatMode.Reverse),
        label = "p"
    )
    Canvas(Modifier.fillMaxSize()) {
        drawRect(Ink)
        val r = size.width * 1.1f
        drawRect(
            Brush.radialGradient(
                listOf(accent.copy(alpha = 0.55f), Color.Transparent),
                center = Offset(size.width * (0.1f + 0.8f * p), size.height * 0.2f), radius = r
            )
        )
        drawRect(
            Brush.radialGradient(
                listOf(Color(0xFF2563EB).copy(alpha = 0.40f), Color.Transparent),
                center = Offset(size.width * (0.9f - 0.8f * p), size.height * 0.8f), radius = r
            )
        )
    }
}

// =====================================================================================
//  SHARED PIECES
// =====================================================================================
@Composable
private fun Cover(url: Any?, modifier: Modifier, accent: Color, radius: Dp = 12.dp) {
    Box(
        modifier.clip(RoundedCornerShape(radius))
            .background(Brush.linearGradient(listOf(accent.copy(alpha = 0.8f), Color(0xFF1B1B2E)))),
        contentAlignment = Alignment.Center
    ) {
        Icon(Icons.Rounded.MusicNote, null, tint = Color.White.copy(alpha = 0.6f))
        if (url != null) AsyncImage(
            model = url, contentDescription = null,
            contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize()
        )
    }
}

@Composable
private fun NavBar(tab: Int, accent: Color, onTab: (Int) -> Unit) {
    val items = listOf(
        Triple("Home", Icons.Rounded.Home, 0),
        Triple("Playlists", Icons.Rounded.QueueMusic, 1),
        Triple("Settings", Icons.Rounded.Palette, 2)
    )
    NavigationBar(containerColor = Color.Black.copy(alpha = 0.55f), contentColor = Color.White) {
        items.forEach { (label, icon, i) ->
            NavigationBarItem(
                selected = tab == i, onClick = { onTab(i) },
                icon = { Icon(icon, label) }, label = { Text(label) },
                colors = NavigationBarItemDefaults.colors(
                    selectedIconColor = Color.White, selectedTextColor = accent,
                    unselectedIconColor = Color.White.copy(alpha = 0.6f),
                    unselectedTextColor = Color.White.copy(alpha = 0.6f),
                    indicatorColor = accent.copy(alpha = 0.35f)
                )
            )
        }
    }
}

@Composable
private fun Header(title: String, subtitle: String? = null, trailing: @Composable () -> Unit = {}) {
    Row(Modifier.fillMaxWidth().padding(top = 12.dp, bottom = 16.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(title, fontSize = 32.sp, fontWeight = FontWeight.Bold)
            if (subtitle != null) Text(subtitle, color = Color.White.copy(alpha = 0.65f))
        }
        trailing()
    }
}

// =====================================================================================
//  HOME
// =====================================================================================
@Composable
private fun HomeScreen(songs: List<Song>, hasPerm: Boolean, state: PlayerState, accent: Color, onAllow: () -> Unit) {
    LazyColumn(contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp)) {
        item { Header("Luminia", "${songs.size} songs on this phone") }
        if (!hasPerm) {
            item {
                Column(Modifier.fillMaxWidth().glass(24).padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text("Let Luminia see your music", fontWeight = FontWeight.SemiBold, fontSize = 18.sp)
                    Text("Luminia plays music files stored on your phone. It only reads them, nothing leaves your device.", color = Color.White.copy(alpha = 0.7f))
                    Button(onClick = onAllow, colors = ButtonDefaults.buttonColors(containerColor = accent)) { Text("Allow access") }
                }
            }
        } else if (songs.isEmpty()) {
            item {
                Column(Modifier.fillMaxWidth().glass(24).padding(20.dp)) {
                    Text("No music found yet", fontWeight = FontWeight.SemiBold, fontSize = 18.sp)
                    Spacer(Modifier.height(6.dp))
                    Text("Copy some music files onto your phone and they'll appear here.", color = Color.White.copy(alpha = 0.7f))
                }
            }
        } else {
            items(songs.size) { i ->
                val s = songs[i]
                SongRow(s, state.current?.id == s.id, accent) { state.play(songs, i) }
            }
        }
    }
}

@Composable
private fun SongRow(song: Song, active: Boolean, accent: Color, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).clickable(onClick = onClick).padding(8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Cover(song.artUri, Modifier.size(52.dp), accent, 10.dp)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(
                song.title, maxLines = 1, overflow = TextOverflow.Ellipsis,
                fontWeight = FontWeight.SemiBold, color = if (active) accent else Color.White
            )
            Text(song.artist, maxLines = 1, overflow = TextOverflow.Ellipsis, color = Color.White.copy(alpha = 0.6f), fontSize = 13.sp)
        }
        Text(fmt(song.durationMs), color = Color.White.copy(alpha = 0.5f), fontSize = 12.sp)
    }
}

// =====================================================================================
//  PLAYLISTS
// =====================================================================================
@Composable
private fun PlaylistsScreen(
    playlists: List<Playlist>, accent: Color,
    onOpen: (Playlist) -> Unit, onAdd: () -> Unit, onDelete: (Playlist) -> Unit
) {
    LazyColumn(contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        item {
            Header("Playlists", "${playlists.size} playlists") {
                Button(onClick = onAdd, colors = ButtonDefaults.buttonColors(containerColor = accent)) {
                    Icon(Icons.Rounded.Add, null); Spacer(Modifier.width(6.dp)); Text("Add playlist")
                }
            }
        }
        if (playlists.isEmpty()) {
            item {
                Column(Modifier.fillMaxWidth().glass(24).padding(20.dp)) {
                    Text("No playlists yet", fontWeight = FontWeight.SemiBold, fontSize = 18.sp)
                    Spacer(Modifier.height(6.dp))
                    Text("Tap “Add playlist” and paste a Spotify playlist link.", color = Color.White.copy(alpha = 0.7f))
                }
            }
        }
        items(playlists, key = { it.id }) { p ->
            Row(
                Modifier.fillMaxWidth().glass(20).clickable { onOpen(p) }.padding(10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Cover(p.coverUrl, Modifier.size(64.dp), accent)
                Spacer(Modifier.width(14.dp))
                Column(Modifier.weight(1f)) {
                    Text(p.name, maxLines = 1, overflow = TextOverflow.Ellipsis, fontWeight = FontWeight.SemiBold, fontSize = 17.sp)
                    Text("0 songs", color = Color.White.copy(alpha = 0.6f), fontSize = 13.sp)
                }
                IconButton(onClick = { onDelete(p) }) { Icon(Icons.Rounded.Delete, "Delete playlist", tint = Color.White.copy(alpha = 0.6f)) }
            }
        }
    }
}

@Composable
private fun PlaylistDetail(p: Playlist, accent: Color, onBack: () -> Unit) {
    Column(Modifier.fillMaxSize().padding(horizontal = 16.dp, vertical = 8.dp)) {
        IconButton(onClick = onBack) { Icon(Icons.Rounded.ArrowBack, "Back") }
        Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
            Cover(p.coverUrl, Modifier.size(200.dp), accent, 24.dp)
            Spacer(Modifier.height(16.dp))
            Text(p.name, fontSize = 26.sp, fontWeight = FontWeight.Bold)
            Text("0 songs", color = Color.White.copy(alpha = 0.6f))
        }
        Spacer(Modifier.height(24.dp))
        Column(Modifier.fillMaxWidth().glass(24).padding(20.dp)) {
            Text("This playlist is empty", fontWeight = FontWeight.SemiBold, fontSize = 18.sp)
            Spacer(Modifier.height(6.dp))
            Text("Luminia read the name and cover from your Spotify link and made this playlist. It doesn't download any songs.", color = Color.White.copy(alpha = 0.7f))
        }
    }
}

@Composable
private fun AddPlaylistDialog(onDismiss: () -> Unit, onCreate: (Playlist) -> Unit) {
    var link by remember { mutableStateOf("") }
    var name by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var err by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()

    AlertDialog(
        onDismissRequest = { if (!busy) onDismiss() },
        title = { Text("Add playlist") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text("Paste a Spotify playlist share link. Luminia scans it and creates a playlist with the same name.", fontSize = 14.sp)
                OutlinedTextField(
                    value = link, onValueChange = { link = it }, enabled = !busy,
                    label = { Text("Spotify playlist link") }, singleLine = true
                )
                OutlinedTextField(
                    value = name, onValueChange = { name = it }, enabled = !busy,
                    label = { Text("Name (optional)") }, singleLine = true
                )
                err?.let { Text(it, color = MaterialTheme.colorScheme.error, fontSize = 13.sp) }
            }
        },
        confirmButton = {
            TextButton(enabled = !busy, onClick = {
                scope.launch {
                    busy = true; err = null
                    val hasLink = Spotify.isPlaylistLink(link)
                    if (!hasLink && name.isBlank()) {
                        err = "That doesn't look like a Spotify playlist link."
                        busy = false; return@launch
                    }
                    val info = if (hasLink) Spotify.fetchInfo(link).getOrNull() else null
                    val finalName = name.ifBlank { info?.first ?: "" }
                    if (finalName.isBlank()) {
                        err = "Couldn't read that playlist. Check your connection, or type a name yourself."
                        busy = false; return@launch
                    }
                    onCreate(Playlist(UUID.randomUUID().toString(), finalName, info?.second, if (hasLink) link.trim() else null))
                    busy = false
                    onDismiss()
                }
            }) { Text(if (busy) "Scanning…" else "Add") }
        },
        dismissButton = { TextButton(enabled = !busy, onClick = onDismiss) { Text("Cancel") } }
    )
}

// =====================================================================================
//  SETTINGS
// =====================================================================================
@Composable
private fun SettingsScreen(
    accentIdx: Int, dim: Float, hasCustomBg: Boolean,
    onPick: () -> Unit, onRemove: () -> Unit, onDim: (Float) -> Unit, onAccent: (Int) -> Unit
) {
    val accent = Accents[accentIdx].second
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Header("Customize", "Make Luminia yours")

        Column(Modifier.fillMaxWidth().glass(24).padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text("Background", fontWeight = FontWeight.SemiBold, fontSize = 18.sp)
            Text("Pick a photo, an animated GIF or a video. Videos loop silently.", color = Color.White.copy(alpha = 0.7f), fontSize = 14.sp)
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Button(onClick = onPick, colors = ButtonDefaults.buttonColors(containerColor = accent)) {
                    Icon(Icons.Rounded.Image, null); Spacer(Modifier.width(6.dp)); Text("Choose background")
                }
                if (hasCustomBg) OutlinedButton(onClick = onRemove) { Text("Remove") }
            }
        }

        Column(Modifier.fillMaxWidth().glass(24).padding(18.dp)) {
            Text("Background dimming", fontWeight = FontWeight.SemiBold, fontSize = 18.sp)
            Text("Darker makes text easier to read.", color = Color.White.copy(alpha = 0.7f), fontSize = 14.sp)
            Slider(value = dim, onValueChange = onDim, valueRange = 0f..0.85f)
        }

        Column(Modifier.fillMaxWidth().glass(24).padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text("Accent color", fontWeight = FontWeight.SemiBold, fontSize = 18.sp)
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Accents.forEachIndexed { i, (name, c) ->
                    Box(
                        Modifier.size(40.dp).clip(CircleShape).background(c)
                            .clickable { onAccent(i) },
                        contentAlignment = Alignment.Center
                    ) { if (i == accentIdx) Icon(Icons.Rounded.Check, name, tint = Color.White) }
                }
            }
        }
    }
}

// =====================================================================================
//  PLAYER UI
// =====================================================================================
@Composable
private fun MiniPlayer(state: PlayerState, accent: Color, onOpen: () -> Unit) {
    val s = state.current ?: return
    Column(Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 6.dp).clip(RoundedCornerShape(18.dp)).background(Color.Black.copy(alpha = 0.6f))) {
        Row(Modifier.clickable(onClick = onOpen).padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
            Cover(s.artUri, Modifier.size(44.dp), accent, 10.dp)
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                Text(s.title, maxLines = 1, overflow = TextOverflow.Ellipsis, fontWeight = FontWeight.SemiBold)
                Text(s.artist, maxLines = 1, overflow = TextOverflow.Ellipsis, color = Color.White.copy(alpha = 0.6f), fontSize = 12.sp)
            }
            IconButton(onClick = { state.prev() }) { Icon(Icons.Rounded.SkipPrevious, "Previous") }
            IconButton(onClick = { state.toggle() }) {
                Icon(if (state.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow, "Play/Pause", modifier = Modifier.size(30.dp))
            }
            IconButton(onClick = { state.next() }) { Icon(Icons.Rounded.SkipNext, "Next") }
        }
        val frac = if (state.duration > 0) (state.position.toFloat() / state.duration).coerceIn(0f, 1f) else 0f
        LinearProgressIndicator(progress = { frac }, modifier = Modifier.fillMaxWidth().height(2.dp), color = accent, trackColor = Color.Transparent)
    }
}

@Composable
private fun NowPlaying(state: PlayerState, accent: Color, onClose: () -> Unit) {
    val s = state.current ?: return
    Box(
        Modifier.fillMaxSize().background(Ink)
            .background(Brush.verticalGradient(listOf(accent.copy(alpha = 0.55f), Color.Transparent)))
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {}
    ) {
        Column(
            Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().padding(horizontal = 24.dp, vertical = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onClose) { Icon(Icons.Rounded.KeyboardArrowDown, "Close", modifier = Modifier.size(32.dp)) }
                Spacer(Modifier.weight(1f))
                Text("Now playing", color = Color.White.copy(alpha = 0.7f))
                Spacer(Modifier.weight(1f))
                Spacer(Modifier.size(48.dp))
            }
            Spacer(Modifier.weight(1f))
            Cover(s.artUri, Modifier.fillMaxWidth().aspectRatio(1f), accent, 28.dp)
            Spacer(Modifier.weight(1f))
            Text(s.title, fontSize = 24.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(s.artist, color = Color.White.copy(alpha = 0.7f), maxLines = 1, overflow = TextOverflow.Ellipsis)
            Spacer(Modifier.height(12.dp))
            Slider(
                value = state.position.toFloat().coerceAtMost(state.duration.toFloat().coerceAtLeast(1f)),
                onValueChange = { state.seek(it.toLong()); state.position = it.toLong() },
                valueRange = 0f..state.duration.toFloat().coerceAtLeast(1f),
                colors = SliderDefaults.colors(thumbColor = Color.White, activeTrackColor = accent)
            )
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text(fmt(state.position), fontSize = 12.sp, color = Color.White.copy(alpha = 0.6f))
                Text(fmt(state.duration), fontSize = 12.sp, color = Color.White.copy(alpha = 0.6f))
            }
            Spacer(Modifier.height(8.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly, verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = { state.toggleShuffle() }) {
                    Icon(Icons.Rounded.Shuffle, "Shuffle", tint = if (state.shuffle) accent else Color.White.copy(alpha = 0.7f))
                }
                IconButton(onClick = { state.prev() }) { Icon(Icons.Rounded.SkipPrevious, "Previous", modifier = Modifier.size(38.dp)) }
                Box(
                    Modifier.size(72.dp).clip(CircleShape).background(Color.White).clickable { state.toggle() },
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        if (state.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow, "Play/Pause",
                        tint = Ink, modifier = Modifier.size(40.dp)
                    )
                }
                IconButton(onClick = { state.next() }) { Icon(Icons.Rounded.SkipNext, "Next", modifier = Modifier.size(38.dp)) }
                IconButton(onClick = { state.cycleRepeat() }) {
                    Icon(
                        if (state.repeat == Player.REPEAT_MODE_ONE) Icons.Rounded.RepeatOne else Icons.Rounded.Repeat, "Repeat",
                        tint = if (state.repeat != Player.REPEAT_MODE_OFF) accent else Color.White.copy(alpha = 0.7f)
                    )
                }
            }
            Spacer(Modifier.height(16.dp))
        }
    }
}
