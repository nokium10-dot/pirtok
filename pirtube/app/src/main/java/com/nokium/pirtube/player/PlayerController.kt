package com.nokium.pirtube.player
import android.content.Context
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackParameters
import androidx.media3.exoplayer.ExoPlayer
class PlayerController(context:Context) {
 val player=ExoPlayer.Builder(context).build()
 fun play(url:String) { player.setMediaItem(MediaItem.fromUri(url));player.prepare();player.playWhenReady=true }
 fun setSpeed(speed:Float) { player.playbackParameters=PlaybackParameters(speed.coerceIn(0.25f,4f)) }
 fun release()=player.release()
}
