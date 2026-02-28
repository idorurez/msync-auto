package com.msync.auto

import android.content.Context
import android.support.v4.media.session.MediaSessionCompat
import android.support.v4.media.session.PlaybackStateCompat
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer

/**
 * PlaybackManager - Wraps ExoPlayer for audio playback
 */
class PlaybackManager(
    context: Context,
    private val mediaSession: MediaSessionCompat,
    private val onStateChange: (Int) -> Unit
) {
    
    private val player: ExoPlayer = ExoPlayer.Builder(context).build()
    private var currentQueue: List<Song> = emptyList()
    private var currentIndex: Int = 0
    
    val currentPosition: Long
        get() = player.currentPosition

    init {
        player.addListener(object : Player.Listener {
            override fun onPlaybackStateChanged(state: Int) {
                val pbState = when (state) {
                    Player.STATE_BUFFERING -> PlaybackStateCompat.STATE_BUFFERING
                    Player.STATE_READY -> {
                        if (player.isPlaying) PlaybackStateCompat.STATE_PLAYING
                        else PlaybackStateCompat.STATE_PAUSED
                    }
                    Player.STATE_ENDED -> {
                        // Auto-advance to next track
                        if (currentIndex < currentQueue.size - 1) {
                            skipToNext()
                        }
                        PlaybackStateCompat.STATE_STOPPED
                    }
                    else -> PlaybackStateCompat.STATE_NONE
                }
                onStateChange(pbState)
            }

            override fun onIsPlayingChanged(isPlaying: Boolean) {
                val state = if (isPlaying) {
                    PlaybackStateCompat.STATE_PLAYING
                } else {
                    PlaybackStateCompat.STATE_PAUSED
                }
                onStateChange(state)
            }
        })
    }

    fun playQueue(songs: List<Song>, startIndex: Int = 0) {
        currentQueue = songs
        currentIndex = startIndex
        
        if (songs.isEmpty()) return
        
        val mediaItems = songs.map { song ->
            MediaItem.fromUri(song.uri)
        }
        
        player.setMediaItems(mediaItems, startIndex, 0)
        player.prepare()
        player.play()
    }

    fun play() {
        player.play()
    }

    fun pause() {
        player.pause()
    }

    fun stop() {
        player.stop()
        onStateChange(PlaybackStateCompat.STATE_STOPPED)
    }

    fun skipToNext(): Song? {
        if (currentIndex < currentQueue.size - 1) {
            currentIndex++
            player.seekToNextMediaItem()
            return currentQueue.getOrNull(currentIndex)
        }
        return null
    }

    fun skipToPrevious(): Song? {
        // If more than 3 seconds in, restart current track
        if (player.currentPosition > 3000) {
            player.seekTo(0)
            return currentQueue.getOrNull(currentIndex)
        }
        
        if (currentIndex > 0) {
            currentIndex--
            player.seekToPreviousMediaItem()
            return currentQueue.getOrNull(currentIndex)
        }
        return null
    }

    fun seekTo(position: Long) {
        player.seekTo(position)
    }

    fun release() {
        player.release()
    }

    fun getCurrentSong(): Song? = currentQueue.getOrNull(currentIndex)
}
