package app.fonaplay

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

// ============================================================ Главная
@Composable
fun HomeScreen() {
    val pal = LocalPal.current
    val scope = rememberCoroutineScope()
    var source by rememberSaveable { mutableStateOf(if (Yandex.loggedIn) "yandex" else "soundcloud") }
    var loading by remember { mutableStateOf(false) }
    val ctx = LocalContext.current
    val perm = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { }

    fun startWave() {
        if (loading) return
        if (source == "local" && !hasAudioPerm(ctx)) { perm.launch(audioPerm()); return }
        loading = true
        scope.launch {
            runCatching { Repo.buildWave(source) }
                .onSuccess { Pl.play(it, 0) }
                .onFailure { Repo.toast = it.message ?: "Не удалось собрать волну" }
            loading = false
        }
    }

    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Image(painterResource(R.drawable.logo), null, Modifier.height(34.dp))
                Spacer(Modifier.weight(1f))
                Text("Привет, ${Repo.acc?.name.orEmpty()}", color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        item { WaveCard(loading, ::startWave) }
        item {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                val opts = listOf("yandex" to "Яндекс Музыка", "soundcloud" to "SoundCloud", "local" to "На устройстве")
                items(opts.size) { i ->
                    FilterChip(source == opts[i].first, { source = opts[i].first }, label = { Text(opts[i].second) })
                }
            }
        }
        if (Repo.history.isNotEmpty()) {
            item { Title("Недавно слушал") }
            itemsIndexed(Repo.history.take(20)) { i, t ->
                TrackRow(t, { Pl.play(Repo.history.take(20), i) })
            }
        }
    }
}

@Composable
fun WaveCard(loading: Boolean, onClick: () -> Unit) {
    val pal = LocalPal.current
    val tr = rememberInfiniteTransition(label = "wave")
    val t by tr.animateFloat(0f, 1f, infiniteRepeatable(tween(2600, easing = LinearEasing), RepeatMode.Restart), label = "p")
    Box(
        Modifier.fillMaxWidth().height(190.dp).clip(RoundedCornerShape(28.dp))
            .background(Brush.linearGradient(listOf(pal.a1, pal.a2)))
            .drawBehind {
                val c = Offset(size.width * 0.82f, size.height * 0.5f)
                for (k in 0..2) {
                    val p = (t + k / 3f) % 1f
                    drawCircle(Color.White.copy(alpha = (1f - p) * 0.28f), radius = 40f + p * size.width * 0.5f, center = c,
                        style = androidx.compose.ui.graphics.drawscope.Stroke(width = 4f))
                }
            }
            .clickable(onClick = onClick).padding(22.dp),
    ) {
        Column(Modifier.align(Alignment.CenterStart)) {
            Text("Моя волна", fontSize = 30.sp, fontWeight = FontWeight.ExtraBold, color = Color.White)
            Text("Микс под настроение из твоих\nлюбимых и новых треков", color = Color.White.copy(alpha = 0.85f), fontSize = 13.sp)
        }
        Box(Modifier.align(Alignment.CenterEnd).size(72.dp).clip(CircleShape).background(Color.White), contentAlignment = Alignment.Center) {
            if (loading) CircularProgressIndicator(Modifier.size(30.dp), color = pal.a1, strokeWidth = 3.dp)
            else Icon(Icons.Rounded.PlayArrow, null, tint = pal.a1, modifier = Modifier.size(42.dp))
        }
    }
}

fun audioPerm() = if (Build.VERSION.SDK_INT >= 33) Manifest.permission.READ_MEDIA_AUDIO else Manifest.permission.READ_EXTERNAL_STORAGE
fun hasAudioPerm(c: android.content.Context) =
    androidx.core.content.ContextCompat.checkSelfPermission(c, audioPerm()) == android.content.pm.PackageManager.PERMISSION_GRANTED

// ============================================================ Поиск
@Composable
fun SearchScreen() {
    val pal = LocalPal.current
    val scope = rememberCoroutineScope()
    var q by rememberSaveable { mutableStateOf("") }
    var src by rememberSaveable { mutableStateOf(if (Yandex.loggedIn) "yandex" else "soundcloud") }
    var results by remember { mutableStateOf<List<Track>>(emptyList()) }
    var loading by remember { mutableStateOf(false) }
    var err by remember { mutableStateOf<String?>(null) }

    fun run() {
        if (q.isBlank() || loading) return
        loading = true; err = null
        scope.launch {
            try {
                results = withContext(Dispatchers.IO) { if (src == "yandex") Yandex.search(q.trim(), 40) else SoundCloud.search(q.trim(), 40) }
                if (results.isEmpty()) err = "Ничего не найдено"
            } catch (e: Exception) { err = e.message ?: "Ошибка поиска" }
            loading = false
        }
    }

    Column(Modifier.fillMaxSize().padding(horizontal = 16.dp)) {
        Spacer(Modifier.height(8.dp))
        TextField(
            q, { q = it }, Modifier.fillMaxWidth(), singleLine = true, shape = RoundedCornerShape(18.dp),
            placeholder = { Text("Трек, артист или ссылка SoundCloud") },
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
            keyboardActions = KeyboardActions(onSearch = { run() }),
            colors = TextFieldDefaults.colors(focusedContainerColor = pal.card, unfocusedContainerColor = pal.card,
                focusedIndicatorColor = Color.Transparent, unfocusedIndicatorColor = Color.Transparent),
        )
        Row(Modifier.padding(vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(src == "yandex", { src = "yandex" }, label = { Text("Яндекс Музыка") })
            FilterChip(src == "soundcloud", { src = "soundcloud" }, label = { Text("SoundCloud") })
        }
        Box(Modifier.fillMaxSize()) {
            LazyColumn(Modifier.fillMaxSize()) { itemsIndexed(results) { i, t -> TrackRow(t, { Pl.play(results, i) }) } }
            if (loading) CircularProgressIndicator(Modifier.align(Alignment.Center), color = pal.a1)
            err?.let { Text(it, Modifier.align(Alignment.Center).padding(24.dp), color = MaterialTheme.colorScheme.onSurfaceVariant) }
        }
    }
}

// ============================================================ Библиотека
@Composable
fun TrackListView(title: String, tracks: List<Track>, onBack: () -> Unit, plName: String? = null) {
    val pal = LocalPal.current
    Column(Modifier.fillMaxSize().padding(horizontal = 16.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onBack) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, null) }
            Text(title, Modifier.weight(1f), fontSize = 20.sp, fontWeight = FontWeight.Bold, maxLines = 1)
            if (plName != null) IconButton({ Repo.deletePlaylist(plName); onBack() }) { Icon(Icons.Rounded.Delete, null, tint = Color.Gray) }
        }
        Row(Modifier.padding(vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                Modifier.clip(RoundedCornerShape(50)).background(Brush.horizontalGradient(listOf(pal.a1, pal.a2)))
                    .clickable { Pl.play(tracks, 0) }.padding(horizontal = 18.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(Icons.Rounded.PlayArrow, null, tint = Color.White)
                Text("Слушать · ${tracks.size}", color = Color.White, fontWeight = FontWeight.Medium)
            }
            Row(
                Modifier.clip(RoundedCornerShape(50)).background(pal.card).clickable { Offline.startAll(tracks) }
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(Icons.Rounded.Download, null, tint = pal.a1)
                Spacer(Modifier.width(6.dp))
                Text("Скачать", fontWeight = FontWeight.Medium)
            }
        }
        LazyColumn(Modifier.fillMaxSize()) { itemsIndexed(tracks) { i, t -> TrackRow(t, { Pl.play(tracks, i) }, plName) } }
    }
}

@Composable
fun LibraryScreen() {
    val pal = LocalPal.current
    val scope = rememberCoroutineScope()
    val ctx = LocalContext.current
    var tab by rememberSaveable { mutableStateOf(0) }
    var detail by remember { mutableStateOf<Triple<String, List<Track>, String?>?>(null) }
    var plOpen by rememberSaveable { mutableStateOf<String?>(null) }
    var loading by remember { mutableStateOf(false) }
    var ypl by remember { mutableStateOf<List<YPl>?>(null) }
    var local by remember { mutableStateOf<List<Track>?>(null) }
    var showNew by remember { mutableStateOf(false) }
    var showLink by remember { mutableStateOf(false) }
    val perm = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ok ->
        if (ok) local = scanLocal(ctx) else Repo.toast = "Нужен доступ к музыке на устройстве"
    }

    fun load(title: String, block: () -> List<Track>) {
        loading = true
        scope.launch {
            try { detail = Triple(title, withContext(Dispatchers.IO) { block() }, null) }
            catch (e: Exception) { Repo.toast = e.message ?: "Ошибка загрузки" }
            loading = false
        }
    }

    LaunchedEffect(tab) {
        if (tab == 2 && Yandex.loggedIn && ypl == null) ypl = runCatching { withContext(Dispatchers.IO) { Yandex.playlists() } }.getOrNull()
        if (tab == 4 && local == null) { if (hasAudioPerm(ctx)) local = scanLocal(ctx) else perm.launch(audioPerm()) }
    }

    val d = detail
    val open = plOpen?.let { n -> Repo.playlists.firstOrNull { it.name == n } }
    if (d != null) { TrackListView(d.first, d.second, { detail = null }); return }
    if (open != null) { TrackListView(open.name, open.tracks, { plOpen = null }, open.name); return }

    Column(Modifier.fillMaxSize()) {
        Title("Библиотека", Modifier.padding(16.dp, 8.dp))
        LazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            val names = listOf("Любимые", "Плейлисты", "Яндекс", "SoundCloud", "Устройство", "Скачано")
            items(names.size) { i -> FilterChip(tab == i, { tab = i }, label = { Text(names[i]) }) }
        }
        Spacer(Modifier.height(8.dp))
        Box(Modifier.fillMaxSize()) {
            when (tab) {
                0 -> if (Repo.favorites.isEmpty()) Empty("Пока пусто — жми ♡ у треков")
                else LazyColumn(contentPadding = PaddingValues(horizontal = 16.dp)) {
                    val favs = Repo.favorites.toList()
                    itemsIndexed(favs) { i, t -> TrackRow(t, { Pl.play(favs, i) }) }
                }
                1 -> LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    item {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            ActionChip("Новый", Icons.Rounded.Add) { showNew = true }
                            ActionChip("Из ссылки", Icons.Rounded.Link) { showLink = true }
                        }
                    }
                    itemsIndexed(Repo.playlists.toList()) { _, p -> ListRow(p.name, "${p.tracks.size} треков") { plOpen = p.name } }
                }
                2 -> if (!Yandex.loggedIn) Empty("Подключи Яндекс Музыку: Профиль → Сервисы")
                else LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    item { ListRow("Мне нравится", "Любимые треки") { load("Мне нравится") { Yandex.liked(500) } } }
                    item { ListRow("Чарт", "Популярное сейчас") { load("Чарт") { Yandex.chart(100) } } }
                    itemsIndexed(ypl.orEmpty()) { _, p -> ListRow(p.title, "${p.count} треков") { load(p.title) { Yandex.playlistTracks(p.kind) } } }
                }
                3 -> if (Repo.scProfile.isBlank()) Empty("Укажи профиль SoundCloud: Профиль → Сервисы")
                else LazyColumn(contentPadding = PaddingValues(16.dp)) {
                    item { ListRow("Лайки SoundCloud", Repo.scProfile) { load("Лайки SoundCloud") { SoundCloud.userLikes(Repo.scProfile, 200) } } }
                }
                5 -> if (Offline.tracks.isEmpty()) Empty("Пока ничего не скачано.\nМеню ⋮ у трека → «Скачать для офлайн»")
                else LazyColumn(contentPadding = PaddingValues(horizontal = 16.dp)) {
                    val off = Offline.tracks.toList()
                    itemsIndexed(off) { i, t -> TrackRow(t, { Pl.play(off, i) }) }
                }
                else -> { val l = local
                    if (l == null) Empty("Нужен доступ к музыке на устройстве")
                    else if (l.isEmpty()) Empty("На устройстве нет музыки")
                    else LazyColumn(contentPadding = PaddingValues(horizontal = 16.dp)) { itemsIndexed(l) { i, t -> TrackRow(t, { Pl.play(l, i) }) } } }
            }
            if (loading) CircularProgressIndicator(Modifier.align(Alignment.Center), color = pal.a1)
        }
    }

    if (showNew) {
        var name by remember { mutableStateOf("") }
        AlertDialog({ showNew = false }, title = { Text("Новый плейлист") },
            text = { OutlinedTextField(name, { name = it }, singleLine = true, label = { Text("Название") }) },
            confirmButton = { TextButton({ if (Repo.createPlaylist(name)) showNew = false else Repo.toast = "Название пустое или занято" }) { Text("Создать") } },
            dismissButton = { TextButton({ showNew = false }) { Text("Отмена") } })
    }
    if (showLink) {
        var link by remember { mutableStateOf("") }
        AlertDialog({ showLink = false }, title = { Text("Импорт по ссылке") },
            text = { OutlinedTextField(link, { link = it }, label = { Text("Плейлист/альбом Яндекса или SoundCloud") }) },
            confirmButton = {
                TextButton({
                    val l = link.trim(); showLink = false; loading = true
                    scope.launch {
                        try {
                            val (name, tracks) = withContext(Dispatchers.IO) { if (l.contains("yandex")) Yandex.fromLink(l) else SoundCloud.fromLink(l) }
                            var n = name; var k = 2
                            while (!Repo.createPlaylist(n, tracks)) { n = "$name ($k)"; k++ }
                            Repo.toast = "Импортировано: $n"
                        } catch (e: Exception) { Repo.toast = e.message ?: "Не удалось импортировать" }
                        loading = false
                    }
                }) { Text("Импорт") }
            },
            dismissButton = { TextButton({ showLink = false }) { Text("Отмена") } })
    }
}

@Composable
fun Empty(text: String) = Box(Modifier.fillMaxSize().padding(32.dp), contentAlignment = Alignment.Center) {
    Text(text, color = MaterialTheme.colorScheme.onSurfaceVariant)
}

@Composable
fun ListRow(title: String, sub: String, onClick: () -> Unit) {
    val pal = LocalPal.current
    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(pal.card).clickable(onClick = onClick).padding(14.dp),
        verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(44.dp).clip(RoundedCornerShape(12.dp)).background(Brush.linearGradient(listOf(pal.a1, pal.a2))), contentAlignment = Alignment.Center) {
            Icon(Icons.Rounded.PlayArrow, null, tint = Color.White)
        }
        Spacer(Modifier.width(12.dp))
        Column { Text(title, fontWeight = FontWeight.Medium, maxLines = 1); Text(sub, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1) }
    }
}

@Composable
fun ActionChip(text: String, icon: androidx.compose.ui.graphics.vector.ImageVector, onClick: () -> Unit) {
    val pal = LocalPal.current
    Row(Modifier.clip(RoundedCornerShape(50)).background(pal.card).clickable(onClick = onClick).padding(horizontal = 14.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically) {
        Icon(icon, null, tint = pal.a1, modifier = Modifier.size(18.dp)); Spacer(Modifier.width(6.dp)); Text(text)
    }
}
