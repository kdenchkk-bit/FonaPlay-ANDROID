package app.fonaplay

import android.content.ComponentName
import android.content.Context
import android.net.Uri
import android.os.Bundle
import android.util.Log
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.ContextCompat
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.datasource.ResolvingDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.session.MediaController
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService
import androidx.media3.session.SessionToken
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.json.JSONObject
import java.io.IOException

/** Фоновый сервис воспроизведения: уведомление и управление с экрана блокировки даёт media3. */
class PlaybackService : MediaSessionService() {
    private var session: MediaSession? = null

    override fun onCreate() {
        super.onCreate()
        val http = DefaultHttpDataSource.Factory().setUserAgent(Net.UA).setAllowCrossProtocolRedirects(true)
        val ds = ResolvingDataSource.Factory(DefaultDataSource.Factory(this, http), StreamResolver())
        val player = ExoPlayer.Builder(this)
            .setMediaSourceFactory(DefaultMediaSourceFactory(this).setDataSourceFactory(ds))
            .setAudioAttributes(AudioAttributes.Builder().setContentType(C.AUDIO_CONTENT_TYPE_MUSIC).setUsage(C.USAGE_MEDIA).build(), true)
            .setHandleAudioBecomingNoisy(true)
            .build()
        session = MediaSession.Builder(this, player).build()
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaSession? = session

    override fun onTaskRemoved(rootIntent: android.content.Intent?) {
        val p = session?.player
        if (p == null || !p.playWhenReady || p.mediaItemCount == 0) stopSelf()
    }

    override fun onDestroy() {
        session?.run { player.release(); release() }
        session = null
        super.onDestroy()
    }
}

/** Ссылка на поток Яндекса/SoundCloud живёт недолго, поэтому получаем её в момент загрузки трека. */
class StreamResolver : ResolvingDataSource.Resolver {
    private val cache = HashMap<String, Pair<String, Long>>()

    override fun resolveDataSpec(dataSpec: DataSpec): DataSpec {
        val u = dataSpec.uri
        if (u.scheme != "fona") return dataSpec
        val source = u.host.orEmpty()
        val id = u.lastPathSegment.orEmpty()
        val key = "$source:$id"
        val off = Offline.fileFor(key)
        if (off.exists()) return dataSpec.buildUpon().setUri(Uri.fromFile(off)).build()
        val ttl = if (source == "yandex") 200_000L else 800_000L
        val hit = synchronized(cache) { cache[key] }
        val url = if (hit != null && System.currentTimeMillis() - hit.second < ttl) hit.first else {
            try {
                val t = Track(source, id, "", "")
                val r = if (source == "yandex") Yandex.streamUrl(t) else SoundCloud.streamUrl(t)
                synchronized(cache) { cache[key] = r to System.currentTimeMillis() }
                r
            } catch (e: Exception) {
                throw IOException(e.message ?: "Не удалось получить поток", e)
            }
        }
        return dataSpec.buildUpon().setUri(Uri.parse(url)).build()
    }
}

/** Управление плеером со стороны интерфейса. */
object Pl {
    private var ctrl: MediaController? = null
    private var ticking = false
    private var errors = 0

    var queue by mutableStateOf<List<Track>>(emptyList())
    var current by mutableStateOf<Track?>(null)
    var playing by mutableStateOf(false)
    var buffering by mutableStateOf(false)
    var pos by mutableLongStateOf(0L)
    var dur by mutableLongStateOf(0L)
    var shuffle by mutableStateOf(false)
    var repeat by mutableIntStateOf(Player.REPEAT_MODE_OFF)

    fun connect(ctx: Context) {
        if (ctrl != null) return
        val token = SessionToken(ctx, ComponentName(ctx, PlaybackService::class.java))
        val f = MediaController.Builder(ctx, token).buildAsync()
        f.addListener({
            val c = runCatching { f.get() }.getOrNull() ?: return@addListener
            ctrl = c
            c.addListener(listener)
            if (c.mediaItemCount > 0 && queue.isEmpty()) {
                queue = (0 until c.mediaItemCount).mapNotNull { trackOf(c.getMediaItemAt(it)) }
            }
            sync(c)
            startTicker()
        }, ContextCompat.getMainExecutor(ctx))
    }

    private fun trackOf(m: MediaItem?): Track? =
        m?.mediaMetadata?.extras?.getString("t")?.let { runCatching { Track.from(JSONObject(it)) }.getOrNull() }

    private fun sync(c: MediaController) {
        current = trackOf(c.currentMediaItem)
        playing = c.isPlaying
        shuffle = c.shuffleModeEnabled
        repeat = c.repeatMode
        current?.let { Repo.pushHistory(it) }
    }

    private val listener = object : Player.Listener {
        override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) { ctrl?.let { sync(it) } }
        override fun onIsPlayingChanged(isPlaying: Boolean) {
            playing = isPlaying
            if (isPlaying) errors = 0 else Repo.saveAll()
        }
        override fun onPlaybackStateChanged(state: Int) { buffering = state == Player.STATE_BUFFERING }
        override fun onShuffleModeEnabledChanged(enabled: Boolean) { shuffle = enabled }
        override fun onRepeatModeChanged(repeatMode: Int) { repeat = repeatMode }
        override fun onPlayerError(error: PlaybackException) {
            Log.e("FonaPlay", "player error", error)
            val c = ctrl ?: return
            Repo.toast = (error.cause?.message ?: error.message ?: "Ошибка воспроизведения")
                .let { if (it.length > 90) it.take(90) + "…" else it }
            if (++errors <= 3 && c.hasNextMediaItem()) {
                c.seekToNextMediaItem(); c.prepare(); c.play()
            }
        }
    }

    private fun startTicker() {
        if (ticking) return
        ticking = true
        Repo.scope.launch {
            var n = 0
            while (true) {
                delay(500)
                val c = ctrl ?: continue
                pos = c.currentPosition.coerceAtLeast(0)
                dur = c.duration.takeIf { it > 0 } ?: (current?.durationMs ?: 0L)
                if (c.isPlaying) {
                    n++
                    if (n % 2 == 0) {
                        current?.let { Repo.addTime(it, 1000) }
                        if (n % 40 == 0) Repo.saveAll()
                    }
                }
            }
        }
    }

    // ------------------------------------------------------------------ команды
    private fun playable(t: Track) = t.source != "local" || t.url.startsWith("content://")

    private fun item(t: Track): MediaItem {
        val uri = if (t.source == "local") Uri.parse(t.url)
        else Uri.Builder().scheme("fona").authority(t.source).appendPath(t.id).build()
        val md = MediaMetadata.Builder().setTitle(t.title).setArtist(t.artist)
            .setArtworkUri(t.coverUrl.takeIf { it.isNotEmpty() }?.let { Uri.parse(it) })
            .setExtras(Bundle().apply { putString("t", t.toJson().toString()) }).build()
        return MediaItem.Builder().setMediaId(t.key).setUri(uri).setMediaMetadata(md).build()
    }

    fun play(tracks: List<Track>, start: Int = 0) {
        val c = ctrl ?: run { Repo.toast = "Плеер ещё запускается, попробуй ещё раз"; return }
        val ok = tracks.filter(::playable)
        if (ok.isEmpty()) { Repo.toast = "Нет треков для воспроизведения"; return }
        val first = tracks.getOrNull(start)
        val idx = ok.indexOfFirst { it.key == first?.key }.coerceAtLeast(0)
        queue = ok
        errors = 0
        c.setMediaItems(ok.map(::item), idx, 0L)
        c.prepare(); c.play()
    }

    fun playNext(t: Track) {
        val c = ctrl ?: return
        if (c.mediaItemCount == 0) { play(listOf(t)); return }
        val at = c.currentMediaItemIndex + 1
        c.addMediaItem(at, item(t))
        queue = queue.toMutableList().also { it.add(at.coerceAtMost(it.size), t) }
        Repo.toast = "Сыграет следующим"
    }

    fun toggle() { ctrl?.let { if (it.isPlaying) it.pause() else it.play() } }
    fun next() { ctrl?.seekToNextMediaItem() }
    fun prev() { ctrl?.let { if (it.currentPosition > 3000) it.seekTo(0) else it.seekToPreviousMediaItem() } }
    fun seek(ms: Long) { ctrl?.seekTo(ms) }
    fun toggleShuffle() { ctrl?.let { it.shuffleModeEnabled = !it.shuffleModeEnabled } }
    fun cycleRepeat() {
        ctrl?.let {
            it.repeatMode = when (it.repeatMode) {
                Player.REPEAT_MODE_OFF -> Player.REPEAT_MODE_ALL
                Player.REPEAT_MODE_ALL -> Player.REPEAT_MODE_ONE
                else -> Player.REPEAT_MODE_OFF
            }
        }
    }

    fun stopAll() {
        ctrl?.let { it.stop(); it.clearMediaItems() }
        queue = emptyList(); current = null; playing = false; pos = 0; dur = 0
    }
}
