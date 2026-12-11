package com.example.features.livestream.gifts

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicInteger
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.sin
import kotlin.random.Random

/**
 * Original Procedural Sound Engine for JapX Live Gifts.
 * Synthesizes 16-bit PCM acoustic identities completely in-memory with zero external/copyrighted audio,
 * respects Android device media volume via AudioAttributes.USAGE_MEDIA, supports user mute,
 * and limits concurrent voices to prevent audio clipping during burst gifting.
 */
object LiveGiftSoundEngine {

    private const val SAMPLE_RATE = 22050
    private const val MAX_CONCURRENT_VOICES = 2
    private const val COOLDOWN_MS = 380L

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val pcmCache = ConcurrentHashMap<String, ShortArray>()
    private val activeVoices = AtomicInteger(0)

    @Volatile
    private var lastPlaybackEpochMs = 0L

    @Volatile
    private var activeTrackJob: Job? = null

    private val _isMuted = MutableStateFlow(false)
    val isMuted: StateFlow<Boolean> = _isMuted.asStateFlow()

    fun setMuted(muted: Boolean) {
        _isMuted.value = muted
        if (muted) {
            activeTrackJob?.cancel()
        }
    }

    fun toggleMute(): Boolean {
        val next = !_isMuted.value
        setMuted(next)
        return next
    }

    fun preloadCommonSounds() {
        scope.launch {
            listOf(
                "sfx_blossom_chime",
                "sfx_butterfly_flutter",
                "sfx_royal_bell",
                "sfx_drum_beat"
            ).forEach { key ->
                pcmCache.getOrPut(key) { synthesizePcm(key) }
            }
        }
    }

    fun playGiftSound(soundAssetKey: String, priority: Boolean = false) {
        if (_isMuted.value) return
        val now = System.currentTimeMillis()
        if (!priority && now - lastPlaybackEpochMs < COOLDOWN_MS) return
        if (!priority && activeVoices.get() >= MAX_CONCURRENT_VOICES) return
        lastPlaybackEpochMs = now

        val job = scope.launch {
            activeVoices.incrementAndGet()
            var track: AudioTrack? = null
            try {
                val samples = pcmCache.getOrPut(soundAssetKey) { synthesizePcm(soundAssetKey) }
                val bufferBytes = samples.size * 2
                val attrs = AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_MEDIA)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                    .build()
                val format = AudioFormat.Builder()
                    .setSampleRate(SAMPLE_RATE)
                    .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                    .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                    .build()

                track = AudioTrack.Builder()
                    .setAudioAttributes(attrs)
                    .setAudioFormat(format)
                    .setBufferSizeInBytes(bufferBytes.coerceAtLeast(AudioTrack.getMinBufferSize(
                        SAMPLE_RATE,
                        AudioFormat.CHANNEL_OUT_MONO,
                        AudioFormat.ENCODING_PCM_16BIT
                    ).coerceAtLeast(2048)))
                    .setTransferMode(AudioTrack.MODE_STATIC)
                    .build()

                track.write(samples, 0, samples.size)
                track.play()
                val playMs = (samples.size * 1000L) / SAMPLE_RATE
                kotlinx.coroutines.delay(playMs + 120L)
            } catch (_: Throwable) {
                // Graceful no-op in headless/Robolectric test environments without audio HAL
            } finally {
                runCatching { track?.stop() }
                runCatching { track?.release() }
                activeVoices.decrementAndGet()
            }
        }
        if (priority) {
            activeTrackJob = job
        }
    }

    internal fun synthesizePcm(soundAssetKey: String): ShortArray {
        return when (soundAssetKey) {
            "sfx_blossom_chime" -> renderSequence(0.85f) { t ->
                val n1 = chime(t, 0.0f, 1046.5f, 0.45f)
                val n2 = chime(t, 0.14f, 1318.5f, 0.45f)
                val n3 = chime(t, 0.28f, 1567.98f, 0.55f)
                (n1 + n2 + n3) * 0.42f
            }
            "sfx_butterfly_flutter" -> renderSequence(1.1f) { t ->
                val flutter = sin(2.0 * PI * 24.0 * t).toFloat() * 0.35f + 0.65f
                val shimmer = chime(t, 0.05f, 1760f, 0.35f) + chime(t, 0.22f, 2093f, 0.4f)
                val air = (Random(42).nextFloat() * 2f - 1f) * exp(-t * 4.5f) * 0.14f * flutter
                (shimmer * flutter + air) * 0.45f
            }
            "sfx_royal_bell" -> renderSequence(1.4f) { t ->
                val f1 = bellHarmonic(t, 0.0f, 587.33f, 1.2f)
                val f2 = bellHarmonic(t, 0.18f, 880.0f, 1.1f)
                (f1 * 0.6f + f2 * 0.5f) * 0.55f
            }
            "sfx_drum_beat" -> renderSequence(1.7f) { t ->
                val hit1 = taikoHit(t, 0.0f, 130f, 55f)
                val hit2 = taikoHit(t, 0.26f, 145f, 58f)
                val hit3 = taikoHit(t, 0.52f, 160f, 62f)
                val hit4 = taikoHit(t, 0.72f, 190f, 70f)
                (hit1 + hit2 + hit3 + hit4) * 0.65f
            }
            "sfx_phoenix_whoosh" -> renderSequence(2.1f) { t ->
                val sweepFreq = 220f + t * 520f
                val noise = (Random((t * 10000).toInt()).nextFloat() * 2f - 1f) * sin((t / 2.1f) * PI).toFloat()
                val fireTone = sin(2.0 * PI * sweepFreq * t).toFloat() * exp(-t * 1.4f) * 0.35f
                val ember = chime(t, 0.9f, 1480f, 0.6f)
                (noise * 0.28f + fireTone + ember * 0.45f) * 0.55f
            }
            "sfx_heart_harmony" -> renderSequence(2.4f) { t ->
                val beat1 = taikoHit(t, 0.0f, 95f, 42f) * 0.7f
                val beat2 = taikoHit(t, 0.22f, 88f, 40f) * 0.55f
                val chord = chime(t, 0.4f, 523.25f, 1.5f) + chime(t, 0.52f, 659.25f, 1.4f) + chime(t, 0.64f, 783.99f, 1.4f)
                (beat1 + beat2 + chord * 0.32f) * 0.55f
            }
            "sfx_lion_roar" -> renderSequence(2.8f) { t ->
                val env = if (t < 0.2f) t / 0.2f else exp(-(t - 0.2f) * 1.1f)
                val mod = sin(2.0 * PI * 32.0 * t).toFloat()
                val f0 = 115f - t * 22f + mod * 14f
                val growl = (sin(2.0 * PI * f0 * t) + 0.55 * sin(2.0 * PI * f0 * 2.0 * t) + 0.3 * sin(2.0 * PI * f0 * 3.0 * t)).toFloat()
                val fanfare = chime(t, 1.4f, 783.99f, 1.0f) * 0.35f
                (growl * env * 0.36f + fanfare) * 0.6f
            }
            "sfx_rocket_launch" -> renderSequence(3.2f) { t ->
                val rumble = sin(2.0 * PI * (60f + t * 180f) * t).toFloat() * 0.3f * exp(-t * 0.6f)
                val noise = (Random((t * 8000).toInt()).nextFloat() * 2f - 1f) * 0.24f * exp(-t * 0.7f)
                val fireworkPop = chime(t, 1.9f, 1568f, 0.7f) + chime(t, 2.2f, 2093f, 0.6f)
                (rumble + noise + fireworkPop * 0.4f) * 0.6f
            }
            "sfx_ocean_horn" -> renderSequence(3.6f) { t ->
                val wave = (Random((t * 4000).toInt()).nextFloat() * 2f - 1f) * 0.16f * sin((t / 3.6f) * PI).toFloat()
                val hornEnv = if (t > 0.4f && t < 2.6f) sin(((t - 0.4f) / 2.2f) * PI).toFloat() else 0f
                val horn = (sin(2.0 * PI * 146.83 * t) + 0.5 * sin(2.0 * PI * 220.0 * t) + 0.25 * sin(2.0 * PI * 293.66 * t)).toFloat()
                (wave + horn * hornEnv * 0.35f) * 0.6f
            }
            "sfx_treasure_coins" -> renderSequence(3.8f) { t ->
                var sum = 0f
                for (i in 0..8) {
                    val start = 0.25f + i * 0.28f
                    sum += chime(t, start, 1850f + (i % 4) * 260f, 0.38f) * 0.32f
                }
                val chestThud = taikoHit(t, 0.0f, 110f, 50f) * 0.55f
                (chestThud + sum) * 0.55f
            }
            "sfx_eagle_cry" -> renderSequence(3.5f) { t ->
                val glide = 2600f - (t.coerceAtMost(1.2f)) * 950f
                val cryEnv = if (t < 1.3f) sin((t / 1.3f) * PI).toFloat() else 0f
                val cry = (sin(2.0 * PI * glide * t) + 0.4 * sin(2.0 * PI * glide * 2.0 * t)).toFloat() * cryEnv * 0.38f
                val wing = (Random((t * 5000).toInt()).nextFloat() * 2f - 1f) * 0.18f * exp(-t * 0.8f)
                (cry + wing) * 0.6f
            }
            "sfx_dragon_roar" -> renderSequence(4.2f) { t ->
                val env = if (t < 0.3f) t / 0.3f else exp(-(t - 0.3f) * 0.85f)
                val f0 = 92f + sin(2.0 * PI * 18.0 * t).toFloat() * 16f
                val roar = (sin(2.0 * PI * f0 * t) + 0.6 * sin(2.0 * PI * f0 * 1.5 * t) + 0.4 * sin(2.0 * PI * f0 * 3.0 * t)).toFloat()
                val crackle = chime(t, 2.2f, 1396.91f, 0.7f) + chime(t, 2.5f, 1760f, 0.7f)
                (roar * env * 0.32f + crackle * 0.3f) * 0.6f
            }
            "sfx_tree_orchestral" -> renderSequence(4.5f) { t ->
                val swell = sin((t / 4.5f) * PI).toFloat()
                val pad = (
                    sin(2.0 * PI * 261.63 * t) +
                        sin(2.0 * PI * 329.63 * t) +
                        sin(2.0 * PI * 392.00 * t) +
                        0.6 * sin(2.0 * PI * 523.25 * t)
                    ).toFloat() * swell * 0.22f
                val leaves = chime(t, 1.5f, 1567.98f, 0.8f) + chime(t, 2.3f, 2093f, 0.8f)
                (pad + leaves * 0.25f) * 0.6f
            }
            "sfx_galaxy_impact" -> renderSequence(5.0f) { t ->
                val subDrop = taikoHit(t, 0.0f, 110f, 36f) * 0.85f
                val cosmicSwell = if (t > 0.35f) sin(((t - 0.35f) / 4.65f) * PI).toFloat() else 0f
                val pad = (
                    sin(2.0 * PI * 220.0 * t) +
                        sin(2.0 * PI * 277.18 * t) +
                        sin(2.0 * PI * 329.63 * t) +
                        0.5 * sin(2.0 * PI * 659.25 * t)
                    ).toFloat() * cosmicSwell * 0.22f
                val starBurst = chime(t, 2.8f, 1760f, 1.1f) * 0.3f
                (subDrop + pad + starBurst) * 0.6f
            }
            "sfx_great_elephant_fanfare" -> renderSequence(7.5f) { t ->
                // Stage 1: Cinematic entrance impact + heavy footsteps (0.0s - 2.4s)
                val introBoom = taikoHit(t, 0.0f, 120f, 38f) * 0.75f
                val step1 = taikoHit(t, 0.75f, 95f, 34f) * 0.65f
                val step2 = taikoHit(t, 1.45f, 92f, 34f) * 0.7f
                val step3 = taikoHit(t, 2.10f, 98f, 36f) * 0.75f

                // Stage 2: Recognizable Elephant Trumpet Call (2.4s - 4.4s)
                var trumpet = 0f
                if (t in 2.4f..4.4f) {
                    val lt = t - 2.4f
                    val trEnv = sin((lt / 2.0f) * PI).toFloat()
                    val pitch = if (lt < 0.7f) 320f + lt * 340f else 558f - (lt - 0.7f) * 95f
                    val vibrato = sin(2.0 * PI * 14.0 * lt).toFloat() * 14f
                    val f = pitch + vibrato
                    trumpet = (
                        sin(2.0 * PI * f * lt) +
                            0.72 * sin(2.0 * PI * f * 2.0 * lt) +
                            0.45 * sin(2.0 * PI * f * 3.0 * lt) +
                            0.25 * sin(2.0 * PI * f * 4.0 * lt)
                        ).toFloat() * trEnv * 0.34f
                }

                // Stage 3: Champagne pop + Golden Royal Fireworks Fanfare (4.4s - 7.5s)
                val corkPop = taikoHit(t, 4.45f, 480f, 140f) * 0.6f
                val fireworks = chime(t, 4.7f, 1046.5f, 0.9f) +
                    chime(t, 5.1f, 1318.5f, 0.9f) +
                    chime(t, 5.5f, 1567.98f, 1.1f) +
                    chime(t, 6.0f, 2093.0f, 1.2f)

                (introBoom + step1 + step2 + step3 + trumpet + corkPop + fireworks * 0.35f) * 0.55f
            }
            else -> renderSequence(0.9f) { t -> chime(t, 0.0f, 1046.5f, 0.5f) * 0.45f }
        }
    }

    private inline fun renderSequence(durationSec: Float, sampleFn: (Float) -> Float): ShortArray {
        val totalSamples = (SAMPLE_RATE * durationSec).toInt().coerceAtLeast(1)
        val out = ShortArray(totalSamples)
        for (i in 0 until totalSamples) {
            val t = i.toFloat() / SAMPLE_RATE.toFloat()
            val v = sampleFn(t).coerceIn(-0.96f, 0.96f)
            out[i] = (v * Short.MAX_VALUE).toInt().toShort()
        }
        return out
    }

    private fun chime(t: Float, startSec: Float, freq: Float, decaySec: Float): Float {
        if (t < startSec) return 0f
        val dt = t - startSec
        val env = exp(-dt / decaySec.coerceAtLeast(0.05f))
        return (sin(2.0 * PI * freq * dt) + 0.35 * sin(2.0 * PI * freq * 2.0 * dt)).toFloat() * env
    }

    private fun bellHarmonic(t: Float, startSec: Float, freq: Float, decaySec: Float): Float {
        if (t < startSec) return 0f
        val dt = t - startSec
        val env = exp(-dt / decaySec.coerceAtLeast(0.05f))
        return (
            sin(2.0 * PI * freq * dt) +
                0.5 * sin(2.0 * PI * freq * 1.5 * dt) +
                0.35 * sin(2.0 * PI * freq * 2.0 * dt)
            ).toFloat() * env
    }

    private fun taikoHit(t: Float, startSec: Float, startFreq: Float, endFreq: Float): Float {
        if (t < startSec) return 0f
        val dt = t - startSec
        if (dt > 0.65f) return 0f
        val freq = endFreq + (startFreq - endFreq) * exp(-dt * 18f)
        val env = exp(-dt * 7.5f)
        return sin(2.0 * PI * freq * dt).toFloat() * env
    }
}
