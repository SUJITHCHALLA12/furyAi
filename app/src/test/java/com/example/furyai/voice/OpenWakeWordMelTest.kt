package com.example.furyai.voice

import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * Regression tests for the mel-output reshape. The shipped melspectrogram
 * model returns a 4-D tensor ([batch, 1, frames, bins]); the original code
 * hard-cast it to a 3-D array type, which threw ClassCastException on the
 * first frame on device and silently disabled wake-word detection.
 */
class OpenWakeWordMelTest {

    private val bins = 32

    @Test
    fun fourDimensionalMelOutputReshapesToFrames() {
        val frames = 3
        // value = f * bins + b, laid out as [1][1][frames][bins]
        val raw = Array(1) {
            Array(1) {
                Array(frames) { f -> FloatArray(bins) { b -> (f * bins + b).toFloat() } }
            }
        }
        val rows = melFramesFromModelOutput(raw, bins)
        assertEquals(frames, rows.size)
        // Reference transform: spec / 10 + 2
        assertEquals(0f / 10f + 2f, rows[0][0], 0.001f)
        assertEquals(31f / 10f + 2f, rows[0][31], 0.001f)
        assertEquals(32f / 10f + 2f, rows[1][0], 0.001f)
        assertEquals(95f / 10f + 2f, rows[2][31], 0.001f)
    }

    @Test
    fun threeDimensionalMelOutputAlsoReshapes() {
        val frames = 2
        // value laid out as [1][frames][bins]
        val raw = Array(1) {
            Array(frames) { f -> FloatArray(bins) { b -> (f * bins + b).toFloat() } }
        }
        val rows = melFramesFromModelOutput(raw, bins)
        assertEquals(frames, rows.size)
        assertEquals(0f / 10f + 2f, rows[0][0], 0.001f)
        assertEquals(63f / 10f + 2f, rows[1][31], 0.001f)
    }

    @Test
    fun missingOrEmptyOutputYieldsNoFrames() {
        assertEquals(0, melFramesFromModelOutput(null, bins).size)
        assertEquals(0, melFramesFromModelOutput(FloatArray(0), bins).size)
    }
}
