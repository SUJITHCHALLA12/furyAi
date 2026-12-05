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
    fun taskClassifierSeparatesConversationFromCommands() {
        assertFalse(FuryPersona.isTaskUtterance("hi"))
        assertFalse(FuryPersona.isTaskUtterance("what can you do?"))
        assertFalse(FuryPersona.isTaskUtterance("thanks"))
        assertTrue(FuryPersona.isPureGratitude("thanks"))
        assertTrue(FuryPersona.isTaskUtterance("open Calculator"))
        assertTrue(FuryPersona.isTaskUtterance("send a message"))
    }

    @Test
    fun spokenResponsesGetRespectfulAddress() {
        // The appended address alternates between "boss" and "sir" (owner's
        // ask, 2026-12-05), so two consecutive lines carry one of each.
        val first = FuryPersona.withAddress("Finished.")
        val second = FuryPersona.withAddress("Finished.")
        assertEquals(setOf("Finished, boss.", "Finished, sir."), setOf(first, second))
        assertEquals("Anytime for you, sir", FuryPersona.withAddress("Anytime for you, sir"))
    }
}
