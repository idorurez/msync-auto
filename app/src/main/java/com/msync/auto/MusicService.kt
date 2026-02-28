package com.msync.auto

import android.app.PendingIntent
import android.content.Intent
import android.os.Bundle
import android.support.v4.media.MediaBrowserCompat
import android.support.v4.media.MediaDescriptionCompat
import android.support.v4.media.MediaMetadataCompat
import android.support.v4.media.session.MediaSessionCompat
import android.support.v4.media.session.PlaybackStateCompat
import androidx.media.MediaBrowserServiceCompat
import kotlinx.coroutines.*

/**
 * MusicService - The core service for Android Auto integration
 * 
 * Android Auto connects to this service to:
 * 1. Browse your music library (onLoadChildren)
 * 2. Control playback (MediaSession callbacks)
 * 3. Display now playing info
 */
class MusicService : MediaBrowserServiceCompat() {

    private lateinit var mediaSession: MediaSessionCompat
    private lateinit var playbackManager: PlaybackManager
    private lateinit var musicLibrary: MusicLibrary
    
    private val serviceScope = CoroutineScope(Dispatchers.Main + SupervisorJob())

    companion object {
        // Browse tree node IDs
        const val MEDIA_ROOT_ID = "root"
        const val MEDIA_SONGS_ID = "songs"
        const val MEDIA_ARTISTS_ID = "artists"
        const val MEDIA_ALBUMS_ID = "albums"
        const val MEDIA_FOLDERS_ID = "folders"
        
        private const val TAG = "MusicService"
    }

    override fun onCreate() {
        super.onCreate()
        
        // Initialize music library scanner
        musicLibrary = MusicLibrary(this)
        
        // Create MediaSession
        val sessionIntent = packageManager?.getLaunchIntentForPackage(packageName)?.let {
            PendingIntent.getActivity(this, 0, it, PendingIntent.FLAG_IMMUTABLE)
        }
        
        mediaSession = MediaSessionCompat(this, TAG).apply {
            setSessionActivity(sessionIntent)
            setCallback(MediaSessionCallback())
            isActive = true
        }
        
        // Set the session token so Android Auto can connect
        sessionToken = mediaSession.sessionToken
        
        // Initialize playback manager with ExoPlayer
        playbackManager = PlaybackManager(this, mediaSession) { state ->
            updatePlaybackState(state)
        }
        
        // Scan for music in background
        serviceScope.launch {
            musicLibrary.scanMusic()
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        serviceScope.cancel()
        playbackManager.release()
        mediaSession.release()
    }

    /**
     * Called when Android Auto (or any MediaBrowser client) connects
     */
    override fun onGetRoot(
        clientPackageName: String,
        clientUid: Int,
        rootHints: Bundle?
    ): BrowserRoot {
        // Return the root of our browse tree
        // Android Auto will then call onLoadChildren with this ID
        return BrowserRoot(MEDIA_ROOT_ID, null)
    }

    /**
     * Called when Android Auto wants to browse a folder
     * This builds the browse tree that appears in the car UI
     */
    override fun onLoadChildren(
        parentId: String,
        result: Result<MutableList<MediaBrowserCompat.MediaItem>>
    ) {
        // Must detach since we're doing async work
        result.detach()
        
        serviceScope.launch {
            val items = when (parentId) {
                MEDIA_ROOT_ID -> buildRootMenu()
                MEDIA_SONGS_ID -> buildSongsList()
                MEDIA_ARTISTS_ID -> buildArtistsList()
                MEDIA_ALBUMS_ID -> buildAlbumsList()
                MEDIA_FOLDERS_ID -> buildFoldersList()
                else -> {
                    // Check if it's an artist or album subfolder
                    when {
                        parentId.startsWith("artist:") -> buildArtistSongs(parentId.removePrefix("artist:"))
                        parentId.startsWith("album:") -> buildAlbumSongs(parentId.removePrefix("album:"))
                        parentId.startsWith("folder:") -> buildFolderSongs(parentId.removePrefix("folder:"))
                        else -> mutableListOf()
                    }
                }
            }
            result.sendResult(items)
        }
    }

    // ==================== Browse Tree Builders ====================

    private fun buildRootMenu(): MutableList<MediaBrowserCompat.MediaItem> {
        return mutableListOf(
            createBrowsableItem(MEDIA_SONGS_ID, "All Songs", "Browse all songs"),
            createBrowsableItem(MEDIA_ARTISTS_ID, "Artists", "Browse by artist"),
            createBrowsableItem(MEDIA_ALBUMS_ID, "Albums", "Browse by album"),
            createBrowsableItem(MEDIA_FOLDERS_ID, "Folders", "Browse by folder")
        )
    }

    private suspend fun buildSongsList(): MutableList<MediaBrowserCompat.MediaItem> {
        return musicLibrary.getAllSongs().map { song ->
            createPlayableItem(song)
        }.toMutableList()
    }

    private suspend fun buildArtistsList(): MutableList<MediaBrowserCompat.MediaItem> {
        return musicLibrary.getArtists().map { artist ->
            createBrowsableItem("artist:$artist", artist, "View songs by $artist")
        }.toMutableList()
    }

    private suspend fun buildAlbumsList(): MutableList<MediaBrowserCompat.MediaItem> {
        return musicLibrary.getAlbums().map { album ->
            createBrowsableItem("album:${album.name}", album.name, album.artist)
        }.toMutableList()
    }

    private suspend fun buildFoldersList(): MutableList<MediaBrowserCompat.MediaItem> {
        return musicLibrary.getFolders().map { folder ->
            createBrowsableItem("folder:$folder", folder.substringAfterLast("/"), "Folder")
        }.toMutableList()
    }

    private suspend fun buildArtistSongs(artist: String): MutableList<MediaBrowserCompat.MediaItem> {
        return musicLibrary.getSongsByArtist(artist).map { song ->
            createPlayableItem(song)
        }.toMutableList()
    }

    private suspend fun buildAlbumSongs(album: String): MutableList<MediaBrowserCompat.MediaItem> {
        return musicLibrary.getSongsByAlbum(album).map { song ->
            createPlayableItem(song)
        }.toMutableList()
    }

    private suspend fun buildFolderSongs(folder: String): MutableList<MediaBrowserCompat.MediaItem> {
        return musicLibrary.getSongsInFolder(folder).map { song ->
            createPlayableItem(song)
        }.toMutableList()
    }

    // ==================== Helper Methods ====================

    private fun createBrowsableItem(
        mediaId: String,
        title: String,
        subtitle: String
    ): MediaBrowserCompat.MediaItem {
        val description = MediaDescriptionCompat.Builder()
            .setMediaId(mediaId)
            .setTitle(title)
            .setSubtitle(subtitle)
            .build()
        return MediaBrowserCompat.MediaItem(
            description,
            MediaBrowserCompat.MediaItem.FLAG_BROWSABLE
        )
    }

    private fun createPlayableItem(song: Song): MediaBrowserCompat.MediaItem {
        val description = MediaDescriptionCompat.Builder()
            .setMediaId(song.id)
            .setTitle(song.title)
            .setSubtitle(song.artist)
            .setDescription(song.album)
            .setMediaUri(song.uri)
            .setIconUri(song.albumArtUri)
            .build()
        return MediaBrowserCompat.MediaItem(
            description,
            MediaBrowserCompat.MediaItem.FLAG_PLAYABLE
        )
    }

    private fun updatePlaybackState(state: Int) {
        val playbackState = PlaybackStateCompat.Builder()
            .setActions(
                PlaybackStateCompat.ACTION_PLAY or
                PlaybackStateCompat.ACTION_PAUSE or
                PlaybackStateCompat.ACTION_SKIP_TO_NEXT or
                PlaybackStateCompat.ACTION_SKIP_TO_PREVIOUS or
                PlaybackStateCompat.ACTION_SEEK_TO or
                PlaybackStateCompat.ACTION_STOP
            )
            .setState(state, playbackManager.currentPosition, 1f)
            .build()
        mediaSession.setPlaybackState(playbackState)
    }

    private fun updateMetadata(song: Song) {
        val metadata = MediaMetadataCompat.Builder()
            .putString(MediaMetadataCompat.METADATA_KEY_MEDIA_ID, song.id)
            .putString(MediaMetadataCompat.METADATA_KEY_TITLE, song.title)
            .putString(MediaMetadataCompat.METADATA_KEY_ARTIST, song.artist)
            .putString(MediaMetadataCompat.METADATA_KEY_ALBUM, song.album)
            .putLong(MediaMetadataCompat.METADATA_KEY_DURATION, song.duration)
            .putString(MediaMetadataCompat.METADATA_KEY_ART_URI, song.albumArtUri?.toString())
            .build()
        mediaSession.setMetadata(metadata)
    }

    // ==================== MediaSession Callbacks ====================

    private inner class MediaSessionCallback : MediaSessionCompat.Callback() {
        
        override fun onPlay() {
            playbackManager.play()
        }

        override fun onPause() {
            playbackManager.pause()
        }

        override fun onStop() {
            playbackManager.stop()
        }

        override fun onSkipToNext() {
            playbackManager.skipToNext()?.let { updateMetadata(it) }
        }

        override fun onSkipToPrevious() {
            playbackManager.skipToPrevious()?.let { updateMetadata(it) }
        }

        override fun onSeekTo(pos: Long) {
            playbackManager.seekTo(pos)
        }

        override fun onPlayFromMediaId(mediaId: String?, extras: Bundle?) {
            mediaId?.let { id ->
                serviceScope.launch {
                    val song = musicLibrary.getSongById(id)
                    if (song != null) {
                        val songs = musicLibrary.getAllSongs()
                        playbackManager.playQueue(songs, songs.indexOf(song))
                        updateMetadata(song)
                    }
                }
            }
        }
    }
}
