package com.mochyy.mochymusic.importer

import java.io.Reader
import java.net.URI
import java.util.Locale

internal enum class PlaylistFileFormat(val extension: String, vararg mimeTypes: String) {
    CSV("csv", "text/csv", "application/csv", "application/vnd.ms-excel", "text/plain", "application/octet-stream"),
    M3U("m3u", "audio/x-mpegurl", "audio/mpegurl", "application/x-mpegurl", "application/vnd.apple.mpegurl", "text/plain", "application/octet-stream");

    val mimeTypes = arrayOf(*mimeTypes)
}

internal data class FilePlaylistEntry(
    val number: Int,
    val title: String? = null,
    val artist: String? = null,
    val album: String? = null,
    val reference: String? = null,
) {
    val usable: Boolean get() = reference != null || (title != null && artist != null)
}

internal class InvalidPlaylistFile : IllegalArgumentException()

internal fun readPlaylistFile(reader: Reader, format: PlaylistFileFormat): List<FilePlaylistEntry> {
    // The recorded size can be absent or inaccurate with Android document providers.
    val text = buildString {
        val buffer = CharArray(8192)
        while (true) {
            val count = reader.read(buffer)
            if (count < 0) break
            if (length + count > 4 * 1024 * 1024) throw InvalidPlaylistFile()
            append(buffer, 0, count)
        }
    }.removePrefix("\uFEFF")
    if ('\u0000' in text || '\uFFFD' in text) throw InvalidPlaylistFile()
    return when (format) {
        PlaylistFileFormat.CSV -> readCsvPlaylist(text)
        PlaylistFileFormat.M3U -> readM3uPlaylist(text)
    }.also { if (it.size > 5000) throw InvalidPlaylistFile() }
}

private fun readCsvPlaylist(text: String): List<FilePlaylistEntry> {
    val firstLine = text.lineSequence().firstOrNull { it.isNotBlank() }.orEmpty()
    val separator = when {
        ';' in firstLine && firstLine.count { it == ';' } > firstLine.count { it == ',' } -> ';'
        '\t' in firstLine && ',' !in firstLine -> '\t'
        else -> ','
    }
    val rows = csvRows(text, separator).filter { row -> row.any(String::isNotBlank) }
    val header = rows.firstOrNull()?.map { it.trim().lowercase(Locale.ROOT).replace('_', ' ') }
        ?: return emptyList()
    fun column(vararg supported: String) = header.indexOfFirst { it in supported }
    val title = column("title", "track name", "track", "song", "song name", "título", "titulo", "canción", "cancion")
    val artist = column("artist", "artist name", "artist name(s)", "artists", "artist names", "artista")
    val album = column("album", "album name", "album title", "álbum")
    val reference = column("video id", "videoid", "youtube id", "youtube url", "track url", "url", "uri", "path", "file", "archivo", "ruta")
    if ((title < 0 || artist < 0) && reference < 0) throw InvalidPlaylistFile()
    return rows.drop(1).mapIndexed { index, row ->
        fun get(column: Int) = row.getOrNull(column)?.trim()?.takeIf(String::isNotEmpty)
        FilePlaylistEntry(index + 2, get(title), get(artist), get(album), get(reference))
    }
}

private fun csvRows(text: String, separator: Char): List<List<String>> {
    val rows = mutableListOf<List<String>>()
    val row = mutableListOf<String>()
    val field = StringBuilder()
    var quoted = false
    var closed = false
    var index = 0

    fun endField() {
        row += field.toString()
        field.clear()
        closed = false
    }

    while (index < text.length) {
        val char = text[index++]
        if (quoted) {
            if (char == '"' && text.getOrNull(index) == '"') {
                field.append('"')
                index++
            } else if (char == '"') {
                quoted = false
                closed = true
            } else {
                field.append(char)
            }
        } else when (char) {
            separator -> endField()
            '\r', '\n' -> {
                if (char == '\r' && text.getOrNull(index) == '\n') index++
                endField()
                rows += row.toList()
                row.clear()
            }
            '"' -> {
                if (closed || field.isNotBlank()) throw InvalidPlaylistFile()
                field.clear()
                quoted = true
            }
            else -> {
                if (closed && !char.isWhitespace()) throw InvalidPlaylistFile()
                if (!closed) field.append(char)
            }
        }
    }
    if (quoted) throw InvalidPlaylistFile()
    if (closed || field.isNotEmpty() || row.isNotEmpty()) {
        endField()
        rows += row.toList()
    }
    return rows
}

private fun readM3uPlaylist(text: String): List<FilePlaylistEntry> {
    val entries = mutableListOf<FilePlaylistEntry>()
    var description: String? = null
    text.lineSequence().forEachIndexed { index, line ->
        val value = line.trim()
        when {
            value.startsWith("#EXT-X-", ignoreCase = true) -> throw InvalidPlaylistFile() // HLS is a stream manifest.
            value.startsWith("#EXTINF:", ignoreCase = true) ->
                description = value.substringAfter(',', "").trim().takeIf(String::isNotEmpty)
            value.isEmpty() || value.startsWith('#') -> Unit
            else -> {
                val split = description?.indexOf(" - ") ?: -1
                entries += FilePlaylistEntry(
                    number = index + 1,
                    title = if (split >= 0) description?.substring(split + 3) else description,
                    artist = if (split >= 0) description?.substring(0, split) else null,
                    reference = value,
                )
                description = null
            }
        }
    }
    return entries
}

private val VideoId = Regex("[A-Za-z0-9_-]{11}")

internal fun playlistFileVideoId(reference: String): String? {
    if (VideoId.matches(reference)) return reference
    val uri = runCatching { URI(reference) }.getOrNull() ?: return null
    if (!uri.scheme.equals("https", ignoreCase = true) || uri.userInfo != null || uri.port != -1) return null
    val id = when (uri.host?.lowercase(Locale.ROOT)) {
        "youtu.be" -> uri.path.removePrefix("/")
        "youtube.com", "www.youtube.com", "music.youtube.com", "m.youtube.com" -> when {
            uri.path == "/watch" -> uri.rawQuery?.split('&')?.singleOrNull { it.startsWith("v=") }?.removePrefix("v=")
            uri.path.startsWith("/shorts/") -> uri.path.removePrefix("/shorts/")
            else -> null
        }
        else -> null
    }
    return id?.takeIf(VideoId::matches)
}
