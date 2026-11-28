package com.example.furyai.agent

import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class AgentActionParserTest {
    @Test
    fun parsesValidActionJson() {
        val action = AgentActionParser.parse("""{"action":"click","elementId":4}""")

        assertEquals("click", action.action)
        assertEquals(4, action.elementId)
    }

    @Test
    fun parsesJsonMarkdownFence() {
        val action = AgentActionParser.parse("""```json
            {"action":"tap_xy","x":500,"y":250}
            ```""")

        assertEquals("tap_xy", action.action)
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
    fun clampsCoordinatesToWholeScreenRange() {
        val action = AgentActionParser.parse("""{"action":"tap_xy","x":1500,"y":-25}""")

        assertEquals(1000f, action.x!!, 0f)
        assertEquals(0f, action.y!!, 0f)
    }
}
