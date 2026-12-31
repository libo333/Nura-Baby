package com.nurababy.app.data.credit

import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CreditApiTest {

    @Test
    fun parsesBalanceFromEnvelope() {
        assertEquals(12, CreditApi.parseCredits("""{"code":0,"msg":"ok","data":{"credits":12}}"""))
        assertEquals(0, CreditApi.parseCredits("""{"code":0,"data":{"credits":0}}"""))
        assertEquals(null, CreditApi.parseCredits("no credits here"))
    }

    @Test
    fun parsesAnswerWithRemainingCredits() {
        val answer = CreditApi.parseAnswer(
            """{"code":0,"msg":"ok","data":{"answer":"Try an earlier nap.","credits":4}}"""
        )
        assertNotNull(answer)
        assertEquals("Try an earlier nap.", answer!!.answer)
        assertEquals(4, answer.credits)
    }

    @Test
    fun unescapesQuotesAndNewlinesInAnswer() {
        val answer = CreditApi.parseAnswer(
            """{"code":0,"data":{"answer":"He said \"hi\"\nnext line","credits":2}}"""
        )
        assertNotNull(answer)
        assertEquals("He said \"hi\"\nnext line", answer!!.answer)
    }

    @Test
    fun malformedAnswerReturnsNull() {
        assertEquals(null, CreditApi.parseAnswer("""{"code":0,"data":{}}"""))
        assertEquals(null, CreditApi.parseAnswer("not json"))
    }

    @Test
    fun escapesQuestionForTheRequestBody() {
        assertEquals("a\\\"b", CreditApi.escape("a\"b"))
        assertEquals("a\\nb", CreditApi.escape("a\nb"))
        assertEquals("plain", CreditApi.escape("plain"))
    }

    @Test
    fun unconfiguredApiFailsWithoutNetwork() = runBlocking {
        val api = CreditApi("")
        assertFalse(api.isConfigured)
        assertTrue(api.balance("token") is CreditResult.Failed)
        assertTrue(api.ask("token", "req", "q") is CreditResult.Failed)
    }

    @Test
    fun blankTokenIsUnauthorized() = runBlocking {
        val api = CreditApi("https://nurababy.sharkai.club")
        assertTrue(api.balance("   ") is CreditResult.Unauthorized)
        assertTrue(api.ask("", "req", "q") is CreditResult.Unauthorized)
    }

    @Test
    fun answerCostMatchesTheDocumentedBaseline() {
        assertEquals(2, CreditApi.AI_ANSWER_COST)
    }
}
