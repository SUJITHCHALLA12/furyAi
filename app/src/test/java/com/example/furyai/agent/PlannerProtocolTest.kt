package com.example.furyai.agent

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Wire-format tests for the Gemini and OpenAI-compatible planner protocols (issue #2). */
class PlannerProtocolTest {

    // ---------- Gemini ----------

    @Test
    fun geminiUrlContainsModel() {
        assertEquals(
            "https://generativelanguage.googleapis.com/v1beta/models/gemini-3.8-flash:generateContent",
            PlannerProtocol.geminiUrl("gemini-3.8-flash")
        )
    }

    @Test
    fun geminiBodyHasTextAndImageParts() {
        val body = JSONObject(PlannerProtocol.geminiBody("do it", "QUJD"))
        val parts = body.getJSONArray("contents").getJSONObject(0).getJSONArray("parts")
        assertEquals(2, parts.length())
        assertEquals("do it", parts.getJSONObject(0).getString("text"))
        assertEquals("QUJD", parts.getJSONObject(1).getJSONObject("inline_data").getString("data"))
    }

    @Test
    fun geminiBodyOmitsImageWhenNoScreenshot() {
        val body = JSONObject(PlannerProtocol.geminiBody("do it", null))
        val parts = body.getJSONArray("contents").getJSONObject(0).getJSONArray("parts")
        assertEquals(1, parts.length())
    }

    @Test
    fun geminiTextBodyHasSystemAndUserTextWithoutImage() {
        val body = JSONObject(PlannerProtocol.geminiTextBody("hello"))
        assertEquals(
            PlannerProtocol.TEXT_REPLY_SYSTEM_PROMPT,
            body.getJSONObject("systemInstruction")
                .getJSONArray("parts")
                .getJSONObject(0)
                .getString("text")
        )
        val parts = body.getJSONArray("contents").getJSONObject(0).getJSONArray("parts")
        assertEquals(1, parts.length())
        assertEquals("hello", parts.getJSONObject(0).getString("text"))
        assertFalse(body.has("generationConfig"))
    }

    @Test
    fun parseGeminiTextReturnsPlainReply() {
        val body = """
            {"candidates":[{"content":{"parts":[{"text":"Hello there."},{"text":" How are you?"}]}}]}
        """.trimIndent()
        assertEquals("Hello there.\n How are you?", PlannerProtocol.parseGeminiText(body))
    }

    @Test
    fun parseGeminiExtractsActionAndUsage() {
        val body = """
            {"candidates":[{"content":{"parts":[{"text":"{\"action\":\"tap\",\"x\":10,\"y\":20}"}]}}],
             "usageMetadata":{"promptTokenCount":812,"candidatesTokenCount":24}}
        """.trimIndent()
        val reply = PlannerProtocol.parseGemini(body)
        assertEquals("tap", reply.action?.action)
        assertEquals(812, reply.usage.promptTokens)
        assertEquals(24, reply.usage.completionTokens)
    }

    @Test
    fun parseGeminiKeepsUsageWhenActionIsGarbage() {
        val body = """
            {"candidates":[{"content":{"parts":[{"text":"not json at all"}]}}],
             "usageMetadata":{"promptTokenCount":10,"candidatesTokenCount":3}}
        """.trimIndent()
        val reply = PlannerProtocol.parseGemini(body)
        assertNull(reply.action)
        assertEquals(10, reply.usage.promptTokens)
    }

    // ---------- OpenAI-compatible ----------

    @Test
    fun openAiUrlAppendsChatCompletions() {
        assertEquals(
            "https://api.example.com/v1/chat/completions",
            PlannerProtocol.openAiUrl("https://api.example.com/v1")
        )
        assertEquals(
            "https://api.example.com/v1/chat/completions",
            PlannerProtocol.openAiUrl("https://api.example.com/v1/")
        )
        assertEquals(
            "https://api.example.com/v1/chat/completions",
            PlannerProtocol.openAiUrl("https://api.example.com/v1/chat/completions")
        )
    }

    @Test
    fun openAiBodyHasModelTextAndImage() {
        val body = JSONObject(PlannerProtocol.openAiBody("my-model", "do it", "QUJD"))
        assertEquals("my-model", body.getString("model"))
        val content = body.getJSONArray("messages").getJSONObject(0).getJSONArray("content")
        assertEquals(2, content.length())
        assertEquals("text", content.getJSONObject(0).getString("type"))
        assertEquals(
            "data:image/jpeg;base64,QUJD",
            content.getJSONObject(1).getJSONObject("image_url").getString("url")
        )
    }

    @Test
    fun openAiBodyOmitsImageWhenNoScreenshot() {
        val body = JSONObject(PlannerProtocol.openAiBody("my-model", "do it", null))
        val content = body.getJSONArray("messages").getJSONObject(0).getJSONArray("content")
        assertEquals(1, content.length())
        assertFalse(content.getJSONObject(0).has("image_url"))
    }

    @Test
    fun openAiTextBodyUsesSystemAndUserMessages() {
        val body = JSONObject(PlannerProtocol.openAiTextBody("my-model", "hello"))
        assertEquals("my-model", body.getString("model"))
        val messages = body.getJSONArray("messages")
        assertEquals(2, messages.length())
        assertEquals("system", messages.getJSONObject(0).getString("role"))
        assertEquals(
            PlannerProtocol.TEXT_REPLY_SYSTEM_PROMPT,
            messages.getJSONObject(0).getString("content")
        )
        assertEquals("user", messages.getJSONObject(1).getString("role"))
        assertEquals("hello", messages.getJSONObject(1).getString("content"))
    }

    @Test
    fun parseOpenAiTextReturnsRawReply() {
        val body = """
            {"choices":[{"message":{"role":"assistant","content":"Hello there."}}]}
        """.trimIndent()
        assertEquals("Hello there.", PlannerProtocol.parseOpenAiText(body))
    }

    @Test
    fun parseOpenAiExtractsActionAndUsage() {
        val body = """
            {"choices":[{"message":{"role":"assistant",
              "content":"{\"action\":\"finish\",\"reason\":\"done\"}"}}],
             "usage":{"prompt_tokens":640,"completion_tokens":18}}
        """.trimIndent()
        val reply = PlannerProtocol.parseOpenAi(body)
        assertEquals("finish", reply.action?.action)
        assertEquals(640, reply.usage.promptTokens)
        assertEquals(18, reply.usage.completionTokens)
        assertTrue(reply.usage.completionTokens!! > 0)
    }

    @Test
    fun parseOpenAiHandlesFencedJson() {
        val body = """
            {"choices":[{"message":{"role":"assistant",
              "content":"```json\n{\"action\":\"home\"}\n```"}}]}
        """.trimIndent()
        val reply = PlannerProtocol.parseOpenAi(body)
        assertEquals("home", reply.action?.action)
        assertNull(reply.usage.promptTokens)
    }
}
