package app.fonaplay

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.DownloadDone
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage

@Composable
fun Cover(url: String, modifier: Modifier = Modifier) {
    val ph = painterResource(R.drawable.cover_default)
    AsyncImage(
        model = url.ifEmpty { null }, contentDescription = null, contentScale = ContentScale.Crop,
        placeholder = ph, error = ph, fallback = ph, modifier = modifier,
    )
}

/** Три прыгающие полоски — индикатор «играет». */
@Composable
fun Equalizer(playing: Boolean, color: Color, modifier: Modifier = Modifier) {
    val tr = rememberInfiniteTransition(label = "eq")
    val hs = listOf(380, 520, 440).mapIndexed { i, ms ->
        tr.animateFloat(0.25f, 1f, infiniteRepeatable(tween(ms, easing = LinearEasing), RepeatMode.Reverse), label = "b$i")
    }
    Row(modifier.height(16.dp), horizontalArrangement = Arrangement.spacedBy(2.dp), verticalAlignment = Alignment.Bottom) {
        hs.forEach { h ->
            Box(Modifier.width(3.dp).height(16.dp * (if (playing) h.value else 0.25f)).clip(RoundedCornerShape(2.dp)).background(color))

        }
    }
}

@Composable
fun Title(text: String, modifier: Modifier = Modifier) =
    Text(text, modifier, fontSize = 20.sp, fontWeight = FontWeight.Bold, color = Color.White)

@Composable
fun TrackRow(t: Track, onClick: () -> Unit, inPlaylist: String? = null) {
    val pal = LocalPal.current
    val active = Pl.current?.key == t.key
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).clickable(onClick = onClick)
            .background(if (active) pal.a1.copy(alpha = 0.14f) else Color.Transparent).padding(horizontal = 8.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(contentAlignment = Alignment.Center) {
            Cover(t.coverUrl, Modifier.size(50.dp).clip(RoundedCornerShape(10.dp)))
            if (active) Box(Modifier.size(50.dp).clip(RoundedCornerShape(10.dp)).background(Color.Black.copy(alpha = 0.45f)), contentAlignment = Alignment.Center) {
                Equalizer(Pl.playing, Color.White)
            }
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(t.title, maxLines = 1, overflow = TextOverflow.Ellipsis, fontWeight = FontWeight.Medium,
                color = if (active) pal.a1 else Color.White)
            Text("${t.artist} · ${sourceName(t.source)}", maxLines = 1, overflow = TextOverflow.Ellipsis, fontSize = 12.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        val dl = Offline.progress[t.key]
        if (dl != null) CircularProgressIndicator(progress = { dl }, modifier = Modifier.size(18.dp), color = pal.a1, strokeWidth = 2.dp)
        else if (Offline.has(t)) Icon(Icons.Rounded.DownloadDone, null, tint = pal.a1, modifier = Modifier.size(18.dp))
        val fav = Repo.isFav(t)
        IconButton(onClick = { Repo.toggleFav(t) }) {
            Icon(if (fav) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder, null, tint = if (fav) pal.a2 else Color.Gray)
        }
        TrackMenu(t, inPlaylist)
    }
}

fun sourceName(s: String) = when (s) { "yandex" -> "Яндекс"; "soundcloud" -> "SoundCloud"; else -> "На устройстве" }

@Composable
fun TrackMenu(t: Track, inPlaylist: String?) {
    var open by remember { mutableStateOf(false) }
    var pick by remember { mutableStateOf(false) }
    Box {
        IconButton(onClick = { open = true }) { Icon(Icons.Rounded.MoreVert, null, tint = Color.Gray) }
        DropdownMenu(open, { open = false }) {
            DropdownMenuItem(text = { Text("Играть следом") }, onClick = { open = false; Pl.playNext(t) })
            if (t.source != "local") {
                val has = Offline.has(t)
                DropdownMenuItem(text = { Text(if (has) "Удалить загрузку" else "Скачать для офлайн") },
                    onClick = { open = false; if (has) Offline.delete(t) else Offline.start(t) })
            }
            DropdownMenuItem(text = { Text("Добавить в плейлист") }, onClick = { open = false; pick = true })
            if (inPlaylist != null) DropdownMenuItem(text = { Text("Убрать из плейлиста") },
                onClick = { open = false; Repo.removeFromPlaylist(inPlaylist, t) })
        }
    }
    if (pick) PlaylistPicker(t) { pick = false }
}

@Composable
fun PlaylistPicker(t: Track, onDone: () -> Unit) {
    var name by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDone,
        title = { Text("В плейлист") },
        text = {
            Column {
                LazyColumn(Modifier.height(if (Repo.playlists.size > 3) 180.dp else 100.dp)) {
                    items(Repo.playlists.toList()) { p ->
                        Text(p.name, Modifier.fillMaxWidth().clickable { Repo.addToPlaylist(p.name, t); onDone() }.padding(vertical = 12.dp))
                    }
                }
                OutlinedTextField(name, { name = it }, label = { Text("Новый плейлист") }, singleLine = true)
            }
        },
        confirmButton = {
            TextButton(onClick = { if (name.isNotBlank()) { Repo.createPlaylist(name); Repo.addToPlaylist(name.trim(), t); onDone() } }) { Text("Создать") }
        },
        dismissButton = { TextButton(onClick = onDone) { Text("Отмена") } },
    )
}
