package com.example.furyai.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class FuryStateHolderTest {

    @Test
    fun chatMessagesAppendAndIgnoreBlankText() {
        val before = FuryStateHolder.state.value.chatMessages.size

        FuryStateHolder.addChatMessage(fromUser = true, text = "  ")
        assertEquals(before, FuryStateHolder.state.value.chatMessages.size)

        FuryStateHolder.addChatMessage(fromUser = true, text = "hello")
        FuryStateHolder.addChatMessage(fromUser = false, text = "Hi, boss.")

        val appended = FuryStateHolder.state.value.chatMessages.takeLast(2)
        assertEquals("hello", appended[0].text)
        assertTrue(appended[0].fromUser)
        assertEquals("Hi, boss.", appended[1].text)
        assertFalse(appended[1].fromUser)
        assertTrue(appended.all { it.timestamp.isNotBlank() })
    }

    @Test
    fun chatHistoryKeepsOnlyTheNewestHundredMessages() {
        val prefix = "chat-test-${System.nanoTime()}"
        repeat(105) { index ->
            FuryStateHolder.addChatMessage(fromUser = true, text = "$prefix-$index")
        }

        val messages = FuryStateHolder.state.value.chatMessages
        assertEquals(100, messages.size)
        assertEquals("$prefix-5", messages.first().text)
        assertEquals("$prefix-104", messages.last().text)
    }

    @Test
    fun historyRedactsLikelyCredentialsAndCodes() {
        val unsafe = FuryChatMessage(
            id = 1L,
            fromUser = true,
            text = "My OTP is 123456",
            timestamp = "12:00:00"
        )

        val stored = FuryChatHistoryStore.historySafeMessage(unsafe)

        assertFalse(stored.text.contains("123456"))
        assertFalse(stored.text.contains("OTP"))
        assertTrue(stored.text.contains("omitted"))
    }
}
