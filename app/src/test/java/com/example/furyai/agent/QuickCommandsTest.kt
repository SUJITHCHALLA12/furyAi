package com.example.furyai.agent

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class QuickCommandsTest {

    @Test
    fun openAppByNameIsALaunch() {
        val action = QuickCommands.parse("Open WhatsApp")
        assertEquals("launch", action?.action)
        assertEquals("whatsapp", action?.packageName)
    }

    @Test
    fun fillerAndAddressAreStripped() {
        val action = QuickCommands.parse("Hey Fury, please open Spotify!")
        assertEquals("launch", action?.action)
        assertEquals("spotify", action?.packageName)
    }

    @Test
    fun multiWordAppNamesAreAllowed() {
        val action = QuickCommands.parse("open google play store")
        assertEquals("launch", action?.action)
        assertEquals("google play store", action?.packageName)
    }

    @Test
    fun chainedRequestsBelongToThePlanner() {
        assertNull(QuickCommands.parse("open WhatsApp and send hello to Ammu"))
        assertNull(QuickCommands.parse("open Settings, then turn on Wi-Fi"))
    }

    @Test
    fun backAndHomeForms() {
        assertEquals("back", QuickCommands.parse("go back")?.action)
        assertEquals("back", QuickCommands.parse("back")?.action)
        assertEquals("home", QuickCommands.parse("go to home screen")?.action)
        assertEquals("home", QuickCommands.parse("home")?.action)
    }

    @Test
    fun waitForms() {
        assertEquals(2f, QuickCommands.parse("wait")?.seconds)
        assertEquals(5f, QuickCommands.parse("wait 5 seconds")?.seconds)
        assertEquals(10f, QuickCommands.parse("wait for 10 s")?.seconds)
    }

    @Test
    fun ordinaryTasksAreNotQuickCommands() {
        assertNull(QuickCommands.parse("send a message to Ammu saying I reached"))
        assertNull(QuickCommands.parse("what is the time"))
        assertNull(QuickCommands.parse("scroll down"))
        assertNull(QuickCommands.parse(""))
    }

    @Test
    fun blockedAppNamesStillParse() {
        // Parsing is not the safety layer: the gate blocks the resolved
        // package. A quick "open PhonePe" must parse so the engine can run
        // the gate check and refuse it, not fall through to the planner.
        val action = QuickCommands.parse("open PhonePe")
        assertEquals("launch", action?.action)
        assertEquals("phonepe", action?.packageName)
    }
}
