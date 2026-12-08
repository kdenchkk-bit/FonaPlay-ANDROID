package app.fonaplay

import android.content.ContentUris
import android.content.Context
import android.provider.MediaStore

fun scanLocal(ctx: Context): List<Track> {
    val out = mutableListOf<Track>()
    val uri = MediaStore.Audio.Media.EXTERNAL_CONTENT_URI
    val proj = arrayOf(
        MediaStore.Audio.Media._ID, MediaStore.Audio.Media.TITLE, MediaStore.Audio.Media.ARTIST,
        MediaStore.Audio.Media.DURATION, MediaStore.Audio.Media.ALBUM_ID,
    )
    ctx.contentResolver.query(uri, proj, "${MediaStore.Audio.Media.IS_MUSIC}!=0", null,
        "${MediaStore.Audio.Media.DATE_ADDED} DESC")?.use { c ->
        while (c.moveToNext()) {
            val id = c.getLong(0)
            out += Track("local", id.toString(), c.getString(1) ?: "Без названия",
                c.getString(2)?.takeIf { it != "<unknown>" } ?: "—", c.getLong(3),
                "content://media/external/audio/albumart/${c.getLong(4)}",
                ContentUris.withAppendedId(uri, id).toString())
        }
    }
    return out
}
