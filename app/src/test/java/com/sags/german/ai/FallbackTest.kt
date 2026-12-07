package com.sags.german.ai

import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Test

class FallbackTest {
    private class Fixed(val answer: String) : AiBackend {
        var calls = 0
        override suspend fun complete(system: String, user: String, maxTokens: Long, longTask: Boolean): String { calls++; return answer }
    }
    private class Failing(val e: AiException) : AiBackend {
        override suspend fun complete(system: String, user: String, maxTokens: Long, longTask: Boolean): String = throw e
    }

    @Test fun usesPrimaryWhenItWorks() = runBlocking {
        val backup = Fixed("azure")
        assertEquals("gemini", FallbackBackend(Fixed("gemini"), backup).complete("s", "u", 10, false))
        assertEquals(0, backup.calls)
    }

    @Test fun switchesToBackupWhenFreeLimitIsUsedUp() = runBlocking {
        assertEquals("azure", FallbackBackend(Failing(AiLimitException("limit")), Fixed("azure")).complete("s", "u", 10, false))
    }

    @Test fun switchesToBackupOnOtherErrors() = runBlocking {
        assertEquals("azure", FallbackBackend(Failing(AiException("offline")), Fixed("azure")).complete("s", "u", 10, false))
    }
}
