package com.example.furyai.agent

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class FuryPersonaTest {
    @Test
    fun appreciationIsRecognizedAsStandaloneGratitude() {
        assertTrue(FuryPersona.isPureGratitude("I appreciate it"))
    }

    @Test
    fun standaloneGratitudeUsesRequestedReply() {
        assertEquals("Anytime for you, sir", FuryPersona.GRATITUDE_REPLY)
    }

    @Test
    fun appreciationWithTaskDoesNotSuppressTask() {
        assertFalse(FuryPersona.isPureGratitude("I appreciate it, open Calculator"))
    }

    @Test
    fun spokenResponsesGetRespectfulAddress() {
        assertEquals("Finished, boss.", FuryPersona.withAddress("Finished."))
        assertEquals("Anytime for you, sir", FuryPersona.withAddress("Anytime for you, sir"))
    }
}
