package com.postpole.dartlane.ui.game

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioManager
import android.media.SoundPool
import java.io.ByteArrayOutputStream
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.PI
import kotlin.math.pow
import kotlin.math.sin

enum class SoundEffect { EXIT, BUMP }

/**
 * The sound for [effect], or null for none: Sound setting off, ringer silent or vibrate, or an
 * effect that has no sound (Restore). Reduced motion does not affect sound.
 */
fun soundFor(effect: GameEffect, soundEnabled: Boolean, ringerSilent: Boolean): SoundEffect? {
    if (!soundEnabled || ringerSilent) return null
    return when (effect) {
        is GameEffect.Exit -> SoundEffect.EXIT
        is GameEffect.Bump -> SoundEffect.BUMP
        is GameEffect.Restore -> null
    }
}

/** The one place the board asks for sound, so tests can see whether and when it was released. */
interface SoundPlayer {
    fun play(effect: SoundEffect)
    fun release()
}

/**
 * Owns a [SoundPlayer] between the game screen's start and stop. [start] and [stop] are safe to
 * call repeatedly: every player that was created is released exactly once.
 */
class SoundSession(
    private val create: () -> SoundPlayer,
    private val ringerSilent: () -> Boolean,
) {
    private var player: SoundPlayer? = null

    fun start() {
        if (player == null) player = create()
    }

    fun stop() {
        player?.release()
        player = null
    }

    fun onEffect(effect: GameEffect, soundEnabled: Boolean) {
        val sound = soundFor(effect, soundEnabled, ringerSilent()) ?: return
        player?.play(sound)
    }
}

/** True while the ringer is in silent or vibrate mode. */
fun isRingerSilent(context: Context): Boolean {
    val audio = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager ?: return false
    return audio.ringerMode != AudioManager.RINGER_MODE_NORMAL
}

/** A SoundPool for game sounds: follows media volume, takes no audio focus. */
class AndroidSoundPlayer(context: Context) : SoundPlayer {
    private val pool: SoundPool = SoundPool.Builder()
        .setMaxStreams(2)
        .setAudioAttributes(
            AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_GAME)
                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                .build(),
        )
        .build()
    private val ids = HashMap<SoundEffect, Int>()
    private val loaded = HashSet<Int>()

    init {
        pool.setOnLoadCompleteListener { _, id, status -> if (status == 0) synchronized(loaded) { loaded.add(id) } }
        val dir = File(context.cacheDir, "sfx").apply { mkdirs() }
        for (effect in SoundEffect.entries) {
            val file = File(dir, "${effect.name.lowercase()}.wav")
            try {
                file.writeBytes(synthesizeWav(effect))
                ids[effect] = pool.load(file.path, 1)
            } catch (_: java.io.IOException) {
                // No sound for this effect; the game goes on.
            }
        }
    }

    override fun play(effect: SoundEffect) {
        val id = ids[effect] ?: return
        if (synchronized(loaded) { id in loaded }) pool.play(id, 1f, 1f, 1, 0, 1f)
    }

    override fun release() {
        pool.release()
    }
}

private const val SAMPLE_RATE = 22_050

/** A short mono 16-bit PCM WAV: a rising chirp for exit, a low falling thump for bump. */
fun synthesizeWav(effect: SoundEffect): ByteArray = when (effect) {
    SoundEffect.EXIT -> wav(chirp(520.0, 880.0, 110, 0.5))
    SoundEffect.BUMP -> wav(chirp(180.0, 110.0, 90, 0.6))
}

private fun chirp(from: Double, to: Double, ms: Int, volume: Double): ShortArray {
    val n = SAMPLE_RATE * ms / 1000
    var phase = 0.0
    return ShortArray(n) { i ->
        val t = i.toDouble() / n
        phase += 2 * PI * (from + (to - from) * t) / SAMPLE_RATE
        val envelope = minOf(1.0, i / (SAMPLE_RATE * 0.005)) * (1 - t).pow(1.5)
        (Short.MAX_VALUE * volume * envelope * sin(phase)).toInt().toShort()
    }
}

private fun wav(samples: ShortArray): ByteArray {
    val dataSize = samples.size * 2
    val header = ByteBuffer.allocate(44).order(ByteOrder.LITTLE_ENDIAN).apply {
        put("RIFF".toByteArray()); putInt(36 + dataSize); put("WAVE".toByteArray())
        put("fmt ".toByteArray()); putInt(16); putShort(1); putShort(1)
        putInt(SAMPLE_RATE); putInt(SAMPLE_RATE * 2); putShort(2); putShort(16)
        put("data".toByteArray()); putInt(dataSize)
    }
    val body = ByteBuffer.allocate(dataSize).order(ByteOrder.LITTLE_ENDIAN).apply { samples.forEach { putShort(it) } }
    return ByteArrayOutputStream().apply { write(header.array()); write(body.array()) }.toByteArray()
}
