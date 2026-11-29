package com.example.furyai.agent

import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class AgentActionParserTest {
    @Test
    fun parsesValidActionJson() {
        val action = AgentActionParser.parse("""{"action":"tap","label":"Settings"}""")

        assertEquals("tap", action.action)
        assertEquals("Settings", action.label)
    }

    @Test
    fun acceptsTheExactElevenActionVocabulary() {
        val samples = listOf(
            """{"action":"launch","package":"com.android.settings"}""",
            """{"action":"tap","x":10,"y":20}""",
            """{"action":"type","text":"wifi"}""",
            """{"action":"swipe","x":1,"y":2,"x2":3,"y2":4}""",
            """{"action":"back"}""",
            """{"action":"home"}""",
            """{"action":"long_press","x":1,"y":2}""",
            """{"action":"double_tap","x":1,"y":2}""",
            """{"action":"wait","seconds":1.0}""",
            """{"action":"takeover"}""",
            """{"action":"finish"}"""
        )

        assertEquals(11, samples.map(AgentActionParser::parse).map { it.action }.distinct().size)
    }

    @Test
    fun parsesJsonMarkdownFence() {
        val action = AgentActionParser.parse("""```json
            {"action":"tap","x":500,"y":250}
            ```""")

        assertEquals("tap", action.action)
        assertEquals(500f, action.x!!, 0f)
        assertEquals(250f, action.y!!, 0f)
    }

    @Test
    fun rejectsUnknownAction() {
        assertThrows(IllegalArgumentException::class.java) {
            AgentActionParser.parse("""{"action":"unknown"}""")
        }
    }

    @Test
    fun rejectsOldActionNames() {
        assertThrows(IllegalArgumentException::class.java) {
            AgentActionParser.parse("""{"action":"open_app"}""")
        }
    }

    @Test
    fun rejectsActionsMissingRequiredFields() {
        val invalidActions = listOf(
            """{"action":"launch"}""",
            """{"action":"tap"}""",
            """{"action":"type"}""",
            """{"action":"swipe","x":1,"y":2}""",
            """{"action":"long_press","x":1}""",
            """{"action":"double_tap","y":2}"""
        )

        invalidActions.forEach { raw ->
            assertThrows(IllegalArgumentException::class.java) {
                AgentActionParser.parse(raw)
            }
        }
    }

    @Test
    fun clampsCoordinatesToWholeScreenRange() {
        val action = AgentActionParser.parse(
            """{"action":"swipe","x":1500,"y":-25,"x2":5000,"y2":999}"""
        )

        assertEquals(1000f, action.x!!, 0f)
        assertEquals(0f, action.y!!, 0f)
        assertEquals(1000f, action.x2!!, 0f)
        assertEquals(999f, action.y2!!, 0f)
    }

    @Test
    fun clampsWaitDurationToSupportedRange() {
        val tooShort = AgentActionParser.parse("""{"action":"wait","seconds":0}""")
        val tooLong = AgentActionParser.parse("""{"action":"wait","seconds":90}""")

        assertEquals(0.1f, tooShort.seconds!!, 0f)
        assertEquals(30f, tooLong.seconds!!, 0f)
    }
}
