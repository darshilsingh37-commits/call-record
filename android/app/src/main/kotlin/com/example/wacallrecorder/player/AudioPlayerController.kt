package com.example.wacallrecorder.player

import android.content.Context
import android.media.MediaPlayer
import android.net.Uri
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

data class PlaybackState(
  val playingUriString: String? = null,
  val isPlaying: Boolean = false,
  val positionMs: Int = 0,
  val durationMs: Int = 0,
)

class AudioPlayerController(
  private val context: Context,
  private val scope: CoroutineScope,
) {
  private val appContext = context.applicationContext
  private var mediaPlayer: MediaPlayer? = null
  private var progressJob: Job? = null

  private val _state = MutableStateFlow(PlaybackState())
  val state: StateFlow<PlaybackState> = _state.asStateFlow()

  fun togglePlay(uriString: String) {
    val current = _state.value
    if (current.playingUriString == uriString && mediaPlayer != null) {
      if (current.isPlaying) {
        mediaPlayer?.pause()
        _state.value = current.copy(isPlaying = false)
      } else {
        mediaPlayer?.start()
        _state.value = current.copy(isPlaying = true)
        startProgressLoop()
      }
      return
    }

    stop()
    try {
      val uri = Uri.parse(uriString)
      val player =
        MediaPlayer().apply {
          setDataSource(appContext, uri)
          prepare()
          setOnCompletionListener {
            _state.value =
              _state.value.copy(isPlaying = false, positionMs = _state.value.durationMs)
          }
          start()
        }
      mediaPlayer = player
      _state.value =
        PlaybackState(
          playingUriString = uriString,
          isPlaying = true,
          positionMs = 0,
          durationMs = player.duration.coerceAtLeast(0),
        )
      startProgressLoop()
    } catch (_: Exception) {
      stop()
    }
  }

  fun seekTo(positionMs: Int) {
    val player = mediaPlayer ?: return
    runCatching { player.seekTo(positionMs.coerceAtLeast(0)) }
    _state.value = _state.value.copy(positionMs = positionMs.coerceAtLeast(0))
  }

  fun stop() {
    progressJob?.cancel()
    progressJob = null
    val player = mediaPlayer
    mediaPlayer = null
    if (player != null) {
      runCatching {
        if (player.isPlaying) player.stop()
      }
      runCatching { player.release() }
    }
    _state.value = PlaybackState()
  }

  private fun startProgressLoop() {
    progressJob?.cancel()
    progressJob =
      scope.launch {
        while (isActive) {
          val player = mediaPlayer ?: break
          val playing = runCatching { player.isPlaying }.getOrDefault(false)
          val pos = runCatching { player.currentPosition }.getOrDefault(_state.value.positionMs)
          _state.value = _state.value.copy(isPlaying = playing, positionMs = pos)
          if (!playing) break
          delay(200L)
        }
      }
  }
}
