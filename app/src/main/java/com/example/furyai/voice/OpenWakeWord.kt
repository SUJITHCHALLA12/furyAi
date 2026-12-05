package com.example.furyai.voice

import ai.onnxruntime.OnnxTensor
import ai.onnxruntime.OrtEnvironment
import ai.onnxruntime.OrtSession
import android.content.Context
import android.util.Log
import java.nio.FloatBuffer

/**
 * On-device wake-word detection with openWakeWord (Apache-2.0) — no account,
 * no licence key, fully offline. Replaces the Porcupine/Picovoice engine,
 * which is enterprise-only now.
 *
 * This is a faithful port of openWakeWord's streaming AudioFeatures pipeline:
 * 16 kHz int16 audio in 80 ms frames -> melspectrogram model -> speech
 * embedding model (76-frame windows, stride 8 mel frames) -> wake-word model
 * over the last 16 embeddings. Model files live in assets/oww/; the two
 * feature models and a stand-in wake model are downloaded at build time (see
 * app/build.gradle.kts). When the owner trains a custom model and drops it at
 * [CUSTOM_MODEL_ASSET], it is preferred automatically over the stand-in.
 *
 * One deliberate deviation from the Python reference: after a detection (and
 * on [reset]) the feature buffer warms up from real audio (~1.3 s) instead of
 * being seeded with embeddings of random noise.
 */
class OpenWakeWordDetector private constructor(
    private val env: OrtEnvironment,
    private val melSession: OrtSession,
    private val embeddingSession: OrtSession,
    private val wakeSession: OrtSession,
    private val threshold: Float,
    /** True when the owner's trained "Fury" model is in use, false for the stand-in. */
    val usesCustomModel: Boolean
) {
    companion object {
        const val SAMPLE_RATE = 16_000
        const val FRAME_LENGTH = 1_280 // 80 ms at 16 kHz

        /** The owner's trained model. When present it replaces the stand-in. */
        const val CUSTOM_MODEL_ASSET = "oww/fury.onnx"

        private const val MEL_ASSET = "oww/melspectrogram.onnx"
        private const val EMBEDDING_ASSET = "oww/embedding_model.onnx"
        private const val FALLBACK_MODEL_ASSET = "oww/hey_jarvis_v0.1.onnx"
        private const val TAG = "OpenWakeWord"

        private const val MEL_BINS = 32
        private const val MEL_BUFFER_MAX = 970 // 10 * 97 frames
        private const val EMBEDDING_WINDOW = 76
        private const val EMBEDDING_STRIDE = 8
        private const val EMBEDDING_DIM = 96
        private const val PREDICTION_FRAMES = 16
        private const val FEATURE_BUFFER_MAX = 120
        private const val RAW_BUFFER_MAX = SAMPLE_RATE * 10

        /** Creates a detector, or null when a model is missing or unreadable. Never throws. */
        fun create(context: Context, threshold: Float = 0.5f): OpenWakeWordDetector? = try {
            val app = context.applicationContext
            val env = OrtEnvironment.getEnvironment()
            fun session(asset: String): OrtSession =
                env.createSession(app.assets.open(asset).readBytes())
            val hasCustom = try {
                app.assets.open(CUSTOM_MODEL_ASSET).close()
                true
            } catch (_: Exception) {
                false
            }
            OpenWakeWordDetector(
                env = env,
                melSession = session(MEL_ASSET),
                embeddingSession = session(EMBEDDING_ASSET),
                wakeSession = session(if (hasCustom) CUSTOM_MODEL_ASSET else FALLBACK_MODEL_ASSET),
                threshold = threshold,
                usesCustomModel = hasCustom
            )
        } catch (e: Exception) {
            Log.e(TAG, "openWakeWord failed to start (${e.javaClass.simpleName})")
            null
        }
    }

    private val rawBuffer = ArrayDeque<Short>()
    private var melBuffer: MutableList<FloatArray> = newMelBuffer()
    private val featureBuffer = mutableListOf<FloatArray>()
    private var accumulatedSamples = 0
    private var rawRemainder = ShortArray(0)

    private fun newMelBuffer(): MutableList<FloatArray> =
        MutableList(EMBEDDING_WINDOW) { FloatArray(MEL_BINS) { 1f } }

    /** Clears all buffers; the next detection needs ~1.3 s of fresh audio first. */
    fun reset() {
        rawBuffer.clear()
        melBuffer = newMelBuffer()
        featureBuffer.clear()
        accumulatedSamples = 0
        rawRemainder = ShortArray(0)
    }

    /**
     * Feeds one 80 ms frame of 16 kHz int16 audio. Returns true exactly once
     * when the wake word is detected; buffers are reset before returning so a
     * stale window cannot re-trigger.
     */
    fun process(frame: ShortArray): Boolean {
        if (!streamingFeatures(frame)) return false
        if (featureBuffer.size < PREDICTION_FRAMES) return false
        val score = predict()
        if (score > threshold) {
            reset()
            return true
        }
        return false
    }

    fun close() {
        runCatching { melSession.close() }
        runCatching { embeddingSession.close() }
        runCatching { wakeSession.close() }
    }

    // ---- streaming feature pipeline (port of AudioFeatures._streaming_features) ----

    private fun streamingFeatures(input: ShortArray): Boolean {
        var x = if (rawRemainder.isNotEmpty()) rawRemainder + input else input
        rawRemainder = ShortArray(0)

        if (accumulatedSamples + x.size >= FRAME_LENGTH) {
            val remainder = (accumulatedSamples + x.size) % FRAME_LENGTH
            if (remainder != 0) {
                val even = x.copyOf(x.size - remainder)
                bufferRaw(even)
                accumulatedSamples += even.size
                rawRemainder = x.copyOfRange(x.size - remainder, x.size)
            } else {
                bufferRaw(x)
                accumulatedSamples += x.size
            }
        } else {
            accumulatedSamples += x.size
            bufferRaw(x)
        }

        var addedEmbedding = false
        if (accumulatedSamples >= FRAME_LENGTH && accumulatedSamples % FRAME_LENGTH == 0) {
            streamingMelspectrogram(accumulatedSamples)
            val chunks = accumulatedSamples / FRAME_LENGTH
            for (i in chunks - 1 downTo 0) {
                val ndx = -EMBEDDING_STRIDE * i
                val end = if (ndx == 0) melBuffer.size else melBuffer.size + ndx
                val start = end - EMBEDDING_WINDOW
                if (start >= 0) {
                    featureBuffer.add(runEmbedding(melBuffer.subList(start, end)))
                    addedEmbedding = true
                }
            }
            accumulatedSamples = 0
        }

        while (featureBuffer.size > FEATURE_BUFFER_MAX) featureBuffer.removeAt(0)
        return addedEmbedding
    }

    private fun bufferRaw(samples: ShortArray) {
        for (s in samples) rawBuffer.addLast(s)
        while (rawBuffer.size > RAW_BUFFER_MAX) rawBuffer.removeFirst()
    }

    private fun streamingMelspectrogram(nSamples: Int) {
        check(rawBuffer.size >= 400) { "At least 400 samples are required" }
        val take = minOf(rawBuffer.size, nSamples + 160 * 3)
        val tail = ShortArray(take)
        var idx = 0
        for (s in rawBuffer) {
            if (idx >= rawBuffer.size - take) tail[idx - (rawBuffer.size - take)] = s
            idx++
        }
        melBuffer.addAll(runMel(tail))
        while (melBuffer.size > MEL_BUFFER_MAX) melBuffer.removeAt(0)
    }

    // ---- ONNX model runners ----

    private fun runMel(samples: ShortArray): List<FloatArray> {
        val buffer = FloatBuffer.allocate(samples.size)
        for (s in samples) buffer.put(s.toFloat())
        buffer.rewind()
        val inputName = melSession.inputNames.iterator().next()
        OnnxTensor.createTensor(env, buffer, longArrayOf(1, samples.size.toLong())).use { tensor ->
            melSession.run(mapOf(inputName to tensor)).use { result ->
                // The reference transform (spec / 10 + 2) is applied by the reshape.
                return melFramesFromModelOutput(result[0].value, MEL_BINS)
            }
        }
    }

    private fun runEmbedding(window: List<FloatArray>): FloatArray {
        val buffer = FloatBuffer.allocate(EMBEDDING_WINDOW * MEL_BINS)
        for (r in 0 until EMBEDDING_WINDOW) {
            for (c in 0 until MEL_BINS) buffer.put(window[r][c])
        }
        buffer.rewind()
        val inputName = embeddingSession.inputNames.iterator().next()
        OnnxTensor.createTensor(
            env, buffer, longArrayOf(1, EMBEDDING_WINDOW.toLong(), MEL_BINS.toLong(), 1)
        ).use { tensor ->
            embeddingSession.run(mapOf(inputName to tensor)).use { result ->
                val flat = flatten(result[0].value)
                check(flat.size >= EMBEDDING_DIM) { "Unexpected embedding size ${flat.size}" }
                return flat.copyOf(EMBEDDING_DIM)
            }
        }
    }

    private fun predict(): Float {
        val start = featureBuffer.size - PREDICTION_FRAMES
        val buffer = FloatBuffer.allocate(PREDICTION_FRAMES * EMBEDDING_DIM)
        for (i in 0 until PREDICTION_FRAMES) {
            for (v in featureBuffer[start + i]) buffer.put(v)
        }
        buffer.rewind()
        val inputName = wakeSession.inputNames.iterator().next()
        OnnxTensor.createTensor(
            env, buffer, longArrayOf(1, PREDICTION_FRAMES.toLong(), EMBEDDING_DIM.toLong())
        ).use { tensor ->
            wakeSession.run(mapOf(inputName to tensor)).use { result ->
                return flatten(result[0].value).firstOrNull() ?: 0f
            }
        }
    }

    private fun flatten(value: Any?): FloatArray = flattenOnnxValue(value)
}

/** Flattens nested ONNX output arrays of any depth into row-major order. */
internal fun flattenOnnxValue(value: Any?): FloatArray = when (value) {
    is FloatArray -> value
    is Array<*> -> {
        val parts = value.map { flattenOnnxValue(it) }
        val out = FloatArray(parts.sumOf { it.size })
        var pos = 0
        for (p in parts) {
            p.copyInto(out, pos)
            pos += p.size
        }
        out
    }
    else -> FloatArray(0)
}

/**
 * Reshapes the mel model's output into per-frame rows, applying the
 * reference transform (spec / 10 + 2). The model returns a 4-D tensor
 * ([batch, 1, frames, bins]); an earlier version hard-cast the output to a
 * 3-D array type, which threw ClassCastException on the first frame on
 * device and silently killed wake-word detection for the rest of the
 * process. Going through [flattenOnnxValue] never casts, and row-major
 * order keeps frames in sequence for both 3-D and 4-D outputs.
 */
internal fun melFramesFromModelOutput(value: Any?, melBins: Int): List<FloatArray> {
    val flat = flattenOnnxValue(value)
    val frameCount = flat.size / melBins
    return (0 until frameCount).map { frame ->
        FloatArray(melBins) { (flat[frame * melBins + it] / 10f) + 2f }
    }
}
