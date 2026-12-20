package eus.christian.myapplication.core.designsystem.feedback

import android.content.Context
import android.media.AudioAttributes
import android.media.SoundPool
import eus.christian.myapplication.R
import java.util.concurrent.ConcurrentHashMap

/** Efectos de sonido breves de la app, independientes del ajuste de sonidos del sistema. */
object AppSoundPlayer {
    private var soundPool: SoundPool? = null
    private val soundIds = ConcurrentHashMap<Int, Int>()
    private val lock = Any()

    private fun resourceFor(sound: UiSound): Int = when (sound) {
        UiSound.CLICK -> R.raw.sound_click
        UiSound.SELECTION -> R.raw.sound_select
        UiSound.START -> R.raw.sound_start
        UiSound.COMPLETE -> R.raw.sound_complete
    }

    private fun pool(): SoundPool {
        soundPool?.let { return it }
        return synchronized(lock) {
            soundPool ?: runCatching {
                val attributes = AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_ASSISTANCE_SONIFICATION)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                    .build()
                SoundPool.Builder()
                    .setMaxStreams(4)
                    .setAudioAttributes(attributes)
                    .build()
            }.getOrNull().also { soundPool = it } ?: error("SoundPool no disponible")
        }
    }

    private fun soundIdFor(context: Context, sound: UiSound): Int {
        val resId = resourceFor(sound)
        return soundIds.getOrPut(resId) {
            pool().load(context.applicationContext, resId, 1)
        }
    }

    fun preload(context: Context) {
        runCatching {
            UiSound.entries.forEach { sound -> soundIdFor(context, sound) }
        }
    }

    fun play(context: Context, sound: UiSound) {
        runCatching {
            val id = soundIdFor(context, sound)
            if (id != 0) {
                pool().play(id, 1f, 1f, 1, 0, 1f)
            }
        }
    }
}
