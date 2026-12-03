package com.harvey.assistant.wakeword

import android.content.Context
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import android.util.Log
import com.k2fsa.sherpa.onnx.KeywordSpotter
import com.k2fsa.sherpa.onnx.KeywordSpotterConfig
import com.k2fsa.sherpa.onnx.FeatureConfig
import com.k2fsa.sherpa.onnx.OnlineModelConfig
import com.k2fsa.sherpa.onnx.OnlineTransducerModelConfig
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.isActive

/**
 * Wraps sherpa-onnx's open-vocabulary KeywordSpotter for a single configurable wake word.
 *
 * This is "open vocabulary" KWS: the encoder/decoder/joiner are a generic streaming model,
 * not one trained specifically on "Harvey". The actual phrase being matched comes from
 * [WakeWordConfig.keywordsFile], which must be generated ahead of time with sherpa-onnx's
 * text2token tool (see docs/WAKE_WORD_SETUP.md). This engine does NOT invent phrase support
 * it doesn't have -- if the keywords file doesn't contain a valid token sequence for the
 * configured phrase, detection for that phrase will simply not fire, and callers should
 * surface that clearly rather than claim it's listening for something it can't recognize.
 */
data class WakeWordConfig(
    val assetsSubdir: String = "kws",
    val encoder: String = "encoder.onnx",
    val decoder: String = "decoder.onnx",
    val joiner: String = "joiner.onnx",
    val tokens: String = "tokens.txt",
    val keywordsFile: String = "keywords.txt",
    val numThreads: Int = 2,
    // Lower = more sensitive (more false accepts). Higher = fewer false accepts, more misses.
    // Tune this per-device; there is no universally correct value.
    val keywordsThreshold: Float = 0.25f,
    val keywordsScore: Float = 2.0f,
    val sampleRateHz: Int = 16000,
)

sealed class WakeWordEvent {
    data class Detected(val keyword: String) : WakeWordEvent()
    data class Error(val message: String, val cause: Throwable? = null) : WakeWordEvent()
    object Listening : WakeWordEvent()
    object Stopped : WakeWordEvent()
}

class HarveyKwsEngine(
    private val context: Context,
    private val config: WakeWordConfig = WakeWordConfig(),
) {
    private var spotter: KeywordSpotter? = null
    private var audioRecord: AudioRecord? = null
    private var job: Job? = null
    private val scope = CoroutineScope(Dispatchers.Default)

    var onEvent: ((WakeWordEvent) -> Unit)? = null

    /** Loads the model from assets. Must be called once before [start]. Returns false on failure
     *  (e.g. model files missing) rather than crashing, so the caller can show a clear message. */
    fun initialize(): Boolean {
        return try {
            val dir = config.assetsSubdir
            val modelConfig = OnlineModelConfig(
                transducer = OnlineTransducerModelConfig(
                    encoder = "$dir/${config.encoder}",
                    decoder = "$dir/${config.decoder}",
                    joiner = "$dir/${config.joiner}",
                ),
                tokens = "$dir/${config.tokens}",
                numThreads = config.numThreads,
                provider = "cpu",
            )
            val featConfig = FeatureConfig(sampleRate = config.sampleRateHz, featureDim = 80)
            val kwsConfig = KeywordSpotterConfig(
                featConfig = featConfig,
                modelConfig = modelConfig,
                maxActivePaths = 4,
                keywordsFile = "${dir}/${config.keywordsFile}",
                keywordsThreshold = config.keywordsThreshold,
                keywordsScore = config.keywordsScore,
            )
            spotter = KeywordSpotter(assetManager = context.assets, config = kwsConfig)
            true
        } catch (t: Throwable) {
            Log.e(TAG, "Failed to initialize KWS engine. Are model files present in " +
                    "assets/${config.assetsSubdir}/? See docs/WAKE_WORD_SETUP.md.", t)
            onEvent?.invoke(WakeWordEvent.Error("KWS init failed: ${t.message}", t))
            false
        }
    }

    @Suppress("MissingPermission") // caller is required to have checked RECORD_AUDIO first
    fun start() {
        val localSpotter = spotter ?: run {
            onEvent?.invoke(WakeWordEvent.Error("start() called before initialize() succeeded"))
            return
        }
        if (job?.isActive == true) return

        val minBufSize = AudioRecord.getMinBufferSize(
            config.sampleRateHz,
            AudioFormat.CHANNEL_IN_MONO,
            AudioFormat.ENCODING_PCM_16BIT,
        )
        val bufferSize = maxOf(minBufSize, config.sampleRateHz / 2)

        audioRecord = AudioRecord(
            MediaRecorder.AudioSource.VOICE_RECOGNITION,
            config.sampleRateHz,
            AudioFormat.CHANNEL_IN_MONO,
            AudioFormat.ENCODING_PCM_16BIT,
            bufferSize,
        )

        val record = audioRecord ?: return
        if (record.state != AudioRecord.STATE_INITIALIZED) {
            onEvent?.invoke(WakeWordEvent.Error("AudioRecord failed to initialize"))
            return
        }

        val stream = localSpotter.createStream()
        record.startRecording()
        onEvent?.invoke(WakeWordEvent.Listening)

        job = scope.launch {
            val chunk = ShortArray(1600) // 100ms @ 16kHz
            while (isActive) {
                val read = record.read(chunk, 0, chunk.size)
                if (read <= 0) continue
                val floatChunk = FloatArray(read) { chunk[it] / 32768.0f }
                stream.acceptWaveform(floatChunk, config.sampleRateHz)
                while (localSpotter.isReady(stream)) {
                    localSpotter.decode(stream)
                    val result = localSpotter.getResult(stream)
                    if (result.keyword.isNotEmpty()) {
                        localSpotter.reset(stream)
                        onEvent?.invoke(WakeWordEvent.Detected(result.keyword))
                    }
                }
            }
        }
    }

    fun stop() {
        job?.cancel()
        job = null
        audioRecord?.let {
            try {
                it.stop()
            } catch (_: IllegalStateException) {
                // already stopped -- not a real error, just defensive
            }
            it.release()
        }
        audioRecord = null
        onEvent?.invoke(WakeWordEvent.Stopped)
    }

    fun release() {
        stop()
        spotter?.release()
        spotter = null
    }

    companion object {
        private const val TAG = "HarveyKwsEngine"
    }
}
