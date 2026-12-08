package app.fonaplay

import android.annotation.SuppressLint
import android.graphics.Bitmap
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material.icons.rounded.RepeatOne
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material3.Button
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.scale
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.media3.common.Player
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject

// ============================================================ Мини-плеер
@Composable
fun MiniPlayer(onOpen: () -> Unit) {
    val pal = LocalPal.current
    val t = Pl.current ?: return
    Column(
        Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 4.dp).clip(RoundedCornerShape(18.dp))
            .background(pal.card).clickable(onClick = onOpen),
    ) {
        Row(Modifier.padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
            Cover(t.coverUrl, Modifier.size(44.dp).clip(RoundedCornerShape(10.dp)))
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                Text(t.title, maxLines = 1, overflow = TextOverflow.Ellipsis, fontWeight = FontWeight.Medium)
                Text(t.artist, maxLines = 1, overflow = TextOverflow.Ellipsis, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            IconButton(Pl::toggle) {
                AnimatedContent(Pl.playing, transitionSpec = { fadeIn(tween(150)) togetherWith fadeOut(tween(150)) }, label = "pp") { p ->
                    Icon(if (p) Icons.Rounded.Pause else Icons.Rounded.PlayArrow, null, Modifier.size(30.dp))
                }
            }
            IconButton(Pl::next) { Icon(Icons.Rounded.SkipNext, null) }
        }
        val prog = if (Pl.dur > 0) (Pl.pos.toFloat() / Pl.dur).coerceIn(0f, 1f) else 0f
        Box(Modifier.fillMaxWidth().height(3.dp).background(Color.White.copy(alpha = 0.08f))) {
            Box(Modifier.fillMaxWidth(prog).fillMaxHeight().background(Brush.horizontalGradient(listOf(pal.a1, pal.a2))))
        }
    }
}

// ============================================================ Экран «Сейчас играет»
@Composable
fun NowPlaying(onClose: () -> Unit) {
    val pal = LocalPal.current
    val t = Pl.current
    val tr = rememberInfiniteTransition(label = "bg")
    val drift by tr.animateFloat(0f, 1f, infiniteRepeatable(tween(9000, easing = LinearEasing), RepeatMode.Reverse), label = "d")
    val coverScale by animateFloatAsState(if (Pl.playing) 1f else 0.86f, spring(Spring.DampingRatioMediumBouncy, Spring.StiffnessLow), label = "cs")
    var dragY by remember { mutableStateOf(0f) }
    var seeking by remember { mutableStateOf<Float?>(null) }

    Box(
        Modifier.fillMaxSize().background(pal.bg)
            .drawBehind {
                drawRect(Brush.radialGradient(listOf(pal.a1.copy(alpha = 0.55f), Color.Transparent),
                    center = Offset(size.width * (0.2f + 0.6f * drift), size.height * 0.22f), radius = size.width * 0.95f))
                drawRect(Brush.radialGradient(listOf(pal.a2.copy(alpha = 0.40f), Color.Transparent),
                    center = Offset(size.width * (0.8f - 0.6f * drift), size.height * 0.75f), radius = size.width * 0.95f))
            }
            .pointerInput(Unit) {
                detectVerticalDragGestures(onDragEnd = { if (dragY > 220f) onClose(); dragY = 0f }) { _, d -> dragY += d }
            }
            .systemBarsPadding().padding(horizontal = 26.dp),
    ) {
        Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClose) { Icon(Icons.Rounded.KeyboardArrowDown, null, Modifier.size(32.dp)) }
                Text("Сейчас играет", Modifier.weight(1f), textAlign = TextAlign.Center, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(Modifier.size(48.dp))
            }
            Spacer(Modifier.weight(0.4f))
            Box(Modifier.fillMaxWidth().aspectRatio(1f).scale(coverScale)
                .shadow(28.dp, RoundedCornerShape(28.dp), ambientColor = pal.a1, spotColor = pal.a1)
                .clip(RoundedCornerShape(28.dp))) {
                AnimatedContent(t?.coverUrl.orEmpty(), transitionSpec = { fadeIn(tween(400)) togetherWith fadeOut(tween(400)) }, label = "cover") { u ->
                    Cover(u, Modifier.fillMaxSize())
                }
            }
            Spacer(Modifier.weight(0.5f))
            Row(verticalAlignment = Alignment.CenterVertically) {
                AnimatedContent(t, transitionSpec = {
                    (slideInVertically(tween(300)) { it / 3 } + fadeIn(tween(300))) togetherWith fadeOut(tween(150))
                }, modifier = Modifier.weight(1f), label = "title") { tt ->
                    Column {
                        Text(tt?.title.orEmpty(), fontSize = 22.sp, fontWeight = FontWeight.Bold, maxLines = 2, overflow = TextOverflow.Ellipsis)
                        Text(tt?.artist.orEmpty(), color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
                if (t != null) {
                    val fav = Repo.isFav(t)
                    val s by animateFloatAsState(if (fav) 1.15f else 1f, spring(Spring.DampingRatioHighBouncy), label = "heart")
                    IconButton({ Repo.toggleFav(t) }) {
                        Icon(if (fav) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder, null, Modifier.scale(s), tint = if (fav) pal.a2 else Color.White)
                    }
                    TrackMenu(t, null)
                }
            }
            val dur = Pl.dur.coerceAtLeast(1L)
            Slider(
                seeking ?: (Pl.pos.toFloat() / dur).coerceIn(0f, 1f), { seeking = it },
                onValueChangeFinished = { seeking?.let { Pl.seek((it * dur).toLong()) }; seeking = null },
                colors = SliderDefaults.colors(thumbColor = Color.White, activeTrackColor = pal.a1, inactiveTrackColor = Color.White.copy(alpha = 0.2f)),
            )
            Row(Modifier.fillMaxWidth()) {
                Text(fmtTime(seeking?.let { (it * dur).toLong() } ?: Pl.pos), fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(Modifier.weight(1f))
                Text(fmtTime(Pl.dur), fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Spacer(Modifier.height(10.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                IconButton(Pl::toggleShuffle) { Icon(Icons.Rounded.Shuffle, null, tint = if (Pl.shuffle) pal.a1 else Color.Gray) }
                IconButton(Pl::prev, Modifier.size(56.dp)) { Icon(Icons.Rounded.SkipPrevious, null, Modifier.size(38.dp)) }
                Box(Modifier.size(72.dp).clip(CircleShape).background(Brush.linearGradient(listOf(pal.a1, pal.a2))).clickable { Pl.toggle() },
                    contentAlignment = Alignment.Center) {
                    if (Pl.buffering && !Pl.playing) CircularProgressIndicator(Modifier.size(34.dp), Color.White, 3.dp)
                    else AnimatedContent(Pl.playing, transitionSpec = { fadeIn(tween(150)) togetherWith fadeOut(tween(150)) }, label = "big") { p ->
                        Icon(if (p) Icons.Rounded.Pause else Icons.Rounded.PlayArrow, null, Modifier.size(42.dp), tint = Color.White)
                    }
                }
                IconButton(Pl::next, Modifier.size(56.dp)) { Icon(Icons.Rounded.SkipNext, null, Modifier.size(38.dp)) }
                IconButton(Pl::cycleRepeat) {
                    Icon(if (Pl.repeat == Player.REPEAT_MODE_ONE) Icons.Rounded.RepeatOne else Icons.Rounded.Repeat, null,
                        tint = if (Pl.repeat == Player.REPEAT_MODE_OFF) Color.Gray else pal.a1)
                }
            }
            Spacer(Modifier.weight(0.5f))
        }
    }
}

// ============================================================ Аккаунты (выбор / создание / импорт)
@Composable
fun AccountsScreen() {
    val pal = LocalPal.current
    val ctx = LocalContext.current
    var accounts by remember { mutableStateOf(Repo.store.all()) }
    var creating by remember { mutableStateOf(accounts.isEmpty()) }
    var pwFor by remember { mutableStateOf<Account?>(null) }
    val importer = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) runCatching { ctx.contentResolver.openInputStream(uri)!!.use { Repo.store.import(it) } }
            .onSuccess { accounts = Repo.store.all(); creating = false; Repo.toast = "Аккаунт «${it.name}» импортирован" }
            .onFailure { Repo.toast = it.message ?: "Не удалось импортировать" }
    }

    Column(Modifier.fillMaxSize().background(pal.bg).systemBarsPadding().verticalScroll(rememberScrollState()).padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally) {
        Spacer(Modifier.height(24.dp))
        androidx.compose.foundation.Image(painterResource(R.drawable.logo), null, Modifier.height(54.dp))
        Spacer(Modifier.height(8.dp))
        Text(if (creating) "Создай аккаунт" else "Выбери аккаунт", fontSize = 22.sp, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(20.dp))
        if (!creating) {
            accounts.forEach { a ->
                Row(Modifier.fillMaxWidth().padding(vertical = 5.dp).clip(RoundedCornerShape(18.dp)).background(pal.card)
                    .clickable { if (a.hasPw) pwFor = a else Repo.open(a) }.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                    Avatar(a.name, 46)
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) { Text(a.name, fontWeight = FontWeight.Medium); Text("@${a.username}", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant) }
                    if (a.hasPw) Icon(Icons.Rounded.Lock, null, tint = Color.Gray)
                }
            }
            Spacer(Modifier.height(10.dp))
            Button({ creating = true }, Modifier.fillMaxWidth()) { Text("Создать аккаунт") }
        } else {
            var name by remember { mutableStateOf("") }
            var user by remember { mutableStateOf("") }
            var pw by remember { mutableStateOf("") }
            OutlinedTextField(name, { name = it }, Modifier.fillMaxWidth(), label = { Text("Имя") }, singleLine = true)
            OutlinedTextField(user, { user = it }, Modifier.fillMaxWidth(), label = { Text("Ник (латиница)") }, singleLine = true)
            OutlinedTextField(pw, { pw = it }, Modifier.fillMaxWidth(), label = { Text("Пароль (необязательно)") }, singleLine = true,
                visualTransformation = PasswordVisualTransformation())
            Spacer(Modifier.height(12.dp))
            Button({
                runCatching { Repo.store.create(user, name, pw) }
                    .onSuccess { Repo.open(it) }.onFailure { Repo.toast = it.message }
            }, Modifier.fillMaxWidth()) { Text("Создать") }
            if (accounts.isNotEmpty()) TextButton({ creating = false }) { Text("Назад") }
        }
        Spacer(Modifier.height(10.dp))
        OutlinedButton({ importer.launch(arrayOf("*/*")) }, Modifier.fillMaxWidth()) { Text("Импорт аккаунта из файла (ПК)") }
    }

    pwFor?.let { a ->
        var pw by remember { mutableStateOf("") }
        AlertDialog({ pwFor = null }, title = { Text("Пароль для ${a.name}") },
            text = { OutlinedTextField(pw, { pw = it }, singleLine = true, visualTransformation = PasswordVisualTransformation()) },
            confirmButton = {
                TextButton({ if (Crypto.check(pw, a.data.optJSONObject("pw"))) { pwFor = null; Repo.open(a) } else Repo.toast = "Неверный пароль" }) { Text("Войти") }
            },
            dismissButton = { TextButton({ pwFor = null }) { Text("Отмена") } })
    }
}

@Composable
fun Avatar(name: String, size: Int) {
    val pal = LocalPal.current
    Box(Modifier.size(size.dp).clip(CircleShape).background(Brush.linearGradient(listOf(pal.a1, pal.a2))), contentAlignment = Alignment.Center) {
        Text(name.take(1).uppercase(), fontWeight = FontWeight.Bold, fontSize = (size / 2.3).sp, color = Color.White)
    }
}

// ============================================================ Профиль и настройки
@Composable
fun ProfileScreen() {
    val pal = LocalPal.current
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var showYandex by remember { mutableStateOf(false) }
    var syncing by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf(false) }
    val a = Repo.acc ?: return

    val exporter = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/zip")) { uri ->
        if (uri != null) {
            Repo.saveAll()
            runCatching { ctx.contentResolver.openOutputStream(uri)!!.use { Repo.store.export(a, it, Repo.cfg, Repo.stats) } }
                .onSuccess { Repo.toast = "Аккаунт сохранён. Открой его в ПК-версии: Настройки → Аккаунт → Импорт" }
                .onFailure { Repo.toast = it.message ?: "Не удалось сохранить" }
        }
    }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(22.dp)).background(pal.card).padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
            Avatar(a.name, 60)
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Text(a.name, fontSize = 20.sp, fontWeight = FontWeight.Bold)
                Text("@${a.username}", color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            TextButton({ Repo.logout() }) { Text("Сменить") }
        }

        Card("Сервисы") {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("Яндекс Музыка", fontWeight = FontWeight.Medium)
                    Text(if (Yandex.loggedIn) "Подключено: ${Repo.yLogin}" else "Не подключено", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                if (Yandex.loggedIn) OutlinedButton({ Repo.disconnectYandex() }) { Text("Отключить") }
                else Button({ showYandex = true }) { Text("Войти") }
            }
            OutlinedTextField(Repo.scProfile, { Repo.scProfile = it; Repo.saveCfg() }, Modifier.fillMaxWidth(), singleLine = true,
                label = { Text("Профиль SoundCloud (ник или ссылка)") })
            Button({
                syncing = true
                scope.launch { Repo.toast = runCatching { Repo.syncMusic() }.getOrElse { it.message ?: "Ошибка синхронизации" }; syncing = false }
            }, Modifier.fillMaxWidth(), enabled = !syncing) {
                if (syncing) CircularProgressIndicator(Modifier.size(18.dp), Color.White, 2.dp) else Text("Синхронизировать музыку")
            }
            Text("Лайки и плейлисты Яндекса и SoundCloud попадут в «Библиотека → Плейлисты».", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }

        Card("Тема") {
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                Pals.forEach { (k, p) ->
                    Box(Modifier.size(44.dp).clip(CircleShape).background(Brush.linearGradient(listOf(p.a1, p.a2)))
                        .border(if (Repo.theme == k) 3.dp else 0.dp, Color.White, CircleShape)
                        .clickable { Repo.theme = k; Repo.saveCfg() })
                }
            }
        }

        Card("Аналитика") { StatsBlock() }

        Card("Загрузки") {
            Text("Скачано: ${Offline.tracks.size} · ${"%.1f".format(Offline.sizeBytes() / 1048576.0)} МБ", color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text("Скачанные треки играют без интернета. Скачать: меню ⋮ у трека или кнопка «Скачать» в списке.", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            OutlinedButton({ Offline.clear() }, Modifier.fillMaxWidth(), enabled = Offline.tracks.isNotEmpty()) { Text("Удалить все загрузки") }
        }

        Card("Перенос аккаунта") {
            Text("Файл аккаунта совместим с ПК-версией: плейлисты, избранное и статистика переносятся в обе стороны. Токены в файл не попадают.",
                fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            OutlinedButton({ exporter.launch("fonaplay_${a.username}.zip") }, Modifier.fillMaxWidth()) { Text("Экспорт аккаунта в файл") }
        }

        TextButton({ confirmDelete = true }, Modifier.align(Alignment.CenterHorizontally)) { Text("Удалить аккаунт", color = Color(0xFFEF4444)) }
        Spacer(Modifier.height(10.dp))
    }

    if (showYandex) YandexLogin({ showYandex = false })
    if (confirmDelete) AlertDialog({ confirmDelete = false }, title = { Text("Удалить аккаунт?") },
        text = { Text("Плейлисты, избранное и статистика на этом телефоне будут удалены.") },
        confirmButton = { TextButton({ confirmDelete = false; Repo.deleteCurrent() }) { Text("Удалить", color = Color(0xFFEF4444)) } },
        dismissButton = { TextButton({ confirmDelete = false }) { Text("Отмена") } })
}

@Composable
fun Card(title: String, content: @Composable () -> Unit) {
    val pal = LocalPal.current
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(22.dp)).background(pal.card).border(1.dp, pal.border, RoundedCornerShape(22.dp)).padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(title, fontSize = 16.sp, fontWeight = FontWeight.Bold)
        content()
    }
}

@SuppressLint("SetJavaScriptEnabled")
@Composable
fun YandexLogin(onDone: () -> Unit) {
    val scope = rememberCoroutineScope()
    var manual by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    fun finish(token: String) {
        if (busy) return
        busy = true
        scope.launch {
            try {
                withContext(Dispatchers.IO) { Repo.connectYandex(token) }
                Repo.toast = "Яндекс Музыка подключена"
                onDone()
            } catch (e: Exception) { Repo.toast = "Не удалось войти: ${e.message}"; busy = false }
        }
    }
    Dialog(onDone, DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        Column(Modifier.fillMaxSize().background(Color(0xFF111111)).systemBarsPadding()) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                TextButton(onDone) { Text("Закрыть") }
                Text("Вход в Яндекс", Modifier.weight(1f), textAlign = TextAlign.Center, fontWeight = FontWeight.Bold)
                Spacer(Modifier.width(80.dp))
            }
            AndroidView({ c ->
                WebView(c).apply {
                    settings.javaScriptEnabled = true
                    settings.domStorageEnabled = true
                    webViewClient = object : WebViewClient() {
                        private fun check(url: String?) {
                            val m = url?.let { Regex("access_token=([^&]+)").find(it) } ?: return
                            finish(m.groupValues[1])
                        }
                        override fun onPageStarted(v: WebView?, url: String?, f: Bitmap?) { check(url) }
                        override fun shouldOverrideUrlLoading(v: WebView?, r: android.webkit.WebResourceRequest?): Boolean {
                            check(r?.url?.toString()); return false
                        }
                    }
                    loadUrl(Yandex.OAUTH_URL)
                }
            }, Modifier.weight(1f).fillMaxWidth())
            Row(Modifier.padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
                OutlinedTextField(manual, { manual = it }, Modifier.weight(1f), singleLine = true, label = { Text("Или вставь токен") })
                Spacer(Modifier.width(8.dp))
                Button({ if (manual.isNotBlank()) finish(manual.trim()) }, enabled = !busy) { Text("OK") }
            }
        }
    }
}

// ============================================================ Аналитика
@Composable
fun StatsBlock() {
    val pal = LocalPal.current
    val v = Repo.statsVersion
    val data = remember(v, Repo.acc?.id) { computeStats() }
    if (data.totalMs == 0L) {
        Text("Послушай что-нибудь — здесь появится статистика.", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 13.sp)
        return
    }
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Stat(fmtDuration(data.totalMs), "время")
        Stat(data.plays.toString(), "прослушиваний")
        Stat(data.days.toString(), "дней")
    }
    val max = (data.week.maxOrNull() ?: 1L).coerceAtLeast(1L)
    Row(Modifier.fillMaxWidth().height(80.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.Bottom) {
        data.week.forEach { ms ->
            val h by animateFloatAsState(ms.toFloat() / max, tween(700), label = "bar")
            Box(Modifier.weight(1f).fillMaxHeight(h.coerceAtLeast(0.04f)).clip(RoundedCornerShape(6.dp)).background(Brush.verticalGradient(listOf(pal.a1, pal.a2))))
        }
    }
    Text("Последние 7 дней", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
    if (data.topArtists.isNotEmpty()) {
        Text("Топ артистов", fontWeight = FontWeight.Medium)
        data.topArtists.forEachIndexed { i, (n, ms) -> Text("${i + 1}. $n · ${fmtDuration(ms)}", fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis) }
    }
    if (data.topTracks.isNotEmpty()) {
        Text("Топ треков", fontWeight = FontWeight.Medium)
        data.topTracks.forEachIndexed { i, (n, ms) -> Text("${i + 1}. $n · ${fmtDuration(ms)}", fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis) }
    }
}

@Composable
fun Stat(value: String, label: String) = Column(horizontalAlignment = Alignment.CenterHorizontally) {
    Text(value, fontSize = 20.sp, fontWeight = FontWeight.Bold)
    Text(label, fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
}

class StatsData(val totalMs: Long, val plays: Int, val days: Int, val week: List<Long>,
                val topArtists: List<Pair<String, Long>>, val topTracks: List<Pair<String, Long>>)

fun computeStats(): StatsData {
    val s = Repo.stats
    val days = s.optJSONObject("days") ?: JSONObject()
    val meta = s.optJSONObject("meta") ?: JSONObject()
    var total = 0L; var plays = 0
    val perTrack = HashMap<String, Long>()
    val perArtist = HashMap<String, Long>()
    val keys = days.keys().asSequence().toList().sorted()
    for (k in keys) {
        val d = days.optJSONObject(k) ?: continue
        total += d.optLong("ms"); plays += d.optInt("plays")
        val tr = d.optJSONObject("tr") ?: continue
        for (tk in tr.keys()) {
            val ms = tr.optJSONArray(tk)?.optLong(0) ?: 0L
            perTrack[tk] = (perTrack[tk] ?: 0L) + ms
            val artist = meta.optJSONObject(tk)?.optString("a").orEmpty()
            for (a in artist.split(",", "&", ";").map { it.trim() }.filter { it.isNotEmpty() }) perArtist[a] = (perArtist[a] ?: 0L) + ms
        }
    }
    val cal = java.util.Calendar.getInstance()
    val fmt = java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.US)
    val week = (6 downTo 0).map { back ->
        val c = cal.clone() as java.util.Calendar
        c.add(java.util.Calendar.DAY_OF_YEAR, -back)
        days.optJSONObject(fmt.format(c.time))?.optLong("ms") ?: 0L
    }
    return StatsData(total, plays, keys.size, week,
        perArtist.entries.sortedByDescending { it.value }.take(5).map { it.key to it.value },
        perTrack.entries.sortedByDescending { it.value }.take(5).map {
            val m = meta.optJSONObject(it.key)
            "${m?.optString("a").orEmpty()} — ${m?.optString("t").orEmpty()}" to it.value
        })
}
