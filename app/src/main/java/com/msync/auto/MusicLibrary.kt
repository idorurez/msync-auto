package com.msync.auto

import android.content.ContentUris
import android.content.Context
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Song data class
 */
data class Song(
    val id: String,
    val title: String,
    val artist: String,
    val album: String,
    val duration: Long,
    val uri: Uri,
    val albumArtUri: Uri?,
    val folder: String
)

data class Album(
    val name: String,
    val artist: String,
    val artUri: Uri?
)

/**
 * MusicLibrary - Scans device for music files
 * 
 * Uses MediaStore to find all audio files.
 * Works with music synced via msync or any other music on the device.
 */
class MusicLibrary(private val context: Context) {
    
    private var songs: List<Song> = emptyList()
    
    /**
     * Scan for all music on the device
     */
    suspend fun scanMusic() = withContext(Dispatchers.IO) {
        val songList = mutableListOf<Song>()
        
        val collection = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            MediaStore.Audio.Media.getContentUri(MediaStore.VOLUME_EXTERNAL)
        } else {
            MediaStore.Audio.Media.EXTERNAL_CONTENT_URI
        }
        
        val projection = arrayOf(
            MediaStore.Audio.Media._ID,
            MediaStore.Audio.Media.TITLE,
            MediaStore.Audio.Media.ARTIST,
            MediaStore.Audio.Media.ALBUM,
            MediaStore.Audio.Media.ALBUM_ID,
            MediaStore.Audio.Media.DURATION,
            MediaStore.Audio.Media.DATA  // File path for folder grouping
        )
        
        // Only get actual music (not ringtones, notifications, etc.)
        val selection = "${MediaStore.Audio.Media.IS_MUSIC} != 0"
        val sortOrder = "${MediaStore.Audio.Media.TITLE} ASC"
        
        context.contentResolver.query(
            collection,
            projection,
            selection,
            null,
            sortOrder
        )?.use { cursor ->
            val idColumn = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media._ID)
            val titleColumn = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.TITLE)
            val artistColumn = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.ARTIST)
            val albumColumn = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.ALBUM)
            val albumIdColumn = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.ALBUM_ID)
            val durationColumn = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.DURATION)
            val dataColumn = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.DATA)
            
            while (cursor.moveToNext()) {
                val id = cursor.getLong(idColumn)
                val title = cursor.getString(titleColumn) ?: "Unknown"
                val artist = cursor.getString(artistColumn) ?: "Unknown Artist"
                val album = cursor.getString(albumColumn) ?: "Unknown Album"
                val albumId = cursor.getLong(albumIdColumn)
                val duration = cursor.getLong(durationColumn)
                val data = cursor.getString(dataColumn) ?: ""
                
                val contentUri = ContentUris.withAppendedId(
                    MediaStore.Audio.Media.EXTERNAL_CONTENT_URI,
                    id
                )
                
                val albumArtUri = ContentUris.withAppendedId(
                    Uri.parse("content://media/external/audio/albumart"),
                    albumId
                )
                
                // Extract folder from file path
                val folder = data.substringBeforeLast("/")
                
                songList.add(
                    Song(
                        id = id.toString(),
                        title = title,
                        artist = artist,
                        album = album,
                        duration = duration,
                        uri = contentUri,
                        albumArtUri = albumArtUri,
                        folder = folder
                    )
                )
            }
        }
        
        songs = songList
    }
    
    suspend fun getAllSongs(): List<Song> {
        if (songs.isEmpty()) scanMusic()
        return songs
    }
    
    suspend fun getSongById(id: String): Song? {
        if (songs.isEmpty()) scanMusic()
        return songs.find { it.id == id }
    }
    
    suspend fun getArtists(): List<String> {
        if (songs.isEmpty()) scanMusic()
        return songs.map { it.artist }.distinct().sorted()
    }
    
    suspend fun getAlbums(): List<Album> {
        if (songs.isEmpty()) scanMusic()
        return songs.groupBy { it.album }.map { (albumName, albumSongs) ->
            Album(
                name = albumName,
                artist = albumSongs.first().artist,
                artUri = albumSongs.first().albumArtUri
            )
        }.sortedBy { it.name }
    }
    
    suspend fun getFolders(): List<String> {
        if (songs.isEmpty()) scanMusic()
        return songs.map { it.folder }.distinct().sorted()
    }
    
    suspend fun getSongsByArtist(artist: String): List<Song> {
        if (songs.isEmpty()) scanMusic()
        return songs.filter { it.artist == artist }
    }
    
    suspend fun getSongsByAlbum(album: String): List<Song> {
        if (songs.isEmpty()) scanMusic()
        return songs.filter { it.album == album }
    }
    
    suspend fun getSongsInFolder(folder: String): List<Song> {
        if (songs.isEmpty()) scanMusic()
        return songs.filter { it.folder == folder }
    }
}
