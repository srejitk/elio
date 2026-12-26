package io.github.srejitk.elio.ui.components

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioManager
import android.media.SoundPool
import android.provider.Settings

enum class Cue { LOG, UNDO, SESSION_START, SESSION_END, GOAL, BELL }

/** Nothing plays unless the ringer is normal and the Settings switch is on; log and undo also follow Touch sounds. */
fun cueAllowed(cue: Cue, ringerNormal: Boolean, touchSounds: Boolean, soundsOn: Boolean): Boolean {
    if (!soundsOn || !ringerNormal) return false
    return if (cue == Cue.LOG || cue == Cue.UNDO) touchSounds else true
}

/** Plays the quiet cues through a SoundPool. Never requests audio focus. A missing raw file is silent. */
class SoundPlayer(private val context: Context) {
    private val pool: SoundPool = SoundPool.Builder()
        .setMaxStreams(2)
        .setAudioAttributes(
            AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_ASSISTANCE_SONIFICATION)
                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                .build(),
        ).build()
    private val ids = HashMap<Cue, Int>()

    init {
        for (c in Cue.entries) {
            val res = context.resources.getIdentifier("cue_" + c.name.lowercase(), "raw", context.packageName)
            if (res != 0) runCatching { pool.load(context, res, 1) }.getOrNull()?.let { ids[c] = it }
        }
    }

    fun play(cue: Cue, soundsOn: Boolean) {
        runCatching {
            val am = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
            val normal = am?.ringerMode == AudioManager.RINGER_MODE_NORMAL
            val touch = Settings.System.getInt(context.contentResolver, Settings.System.SOUND_EFFECTS_ENABLED, 1) == 1
            if (!cueAllowed(cue, normal, touch, soundsOn)) return
            val id = ids[cue] ?: return
            pool.play(id, 0.6f, 0.6f, 1, 0, 1f)
        }
    }

    fun release() = pool.release()
}
