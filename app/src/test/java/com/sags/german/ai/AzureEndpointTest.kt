package com.sags.german.ai

import org.junit.Assert.assertEquals
import org.junit.Test

class AzureEndpointTest {
    private fun n(s: String) = AzureOpenAiBackend.normalizeEndpoint(s)

    @Test fun plainResourceUrl() = assertEquals("https://sags.openai.azure.com", n("https://sags.openai.azure.com/"))

    @Test fun missingScheme() = assertEquals("https://sags.openai.azure.com", n("sags.openai.azure.com"))

    @Test fun fullTargetUriFromPortal() = assertEquals(
        "https://sags.openai.azure.com",
        n("https://sags.openai.azure.com/openai/deployments/gpt-4.1-mini/chat/completions?api-version=2025-01-01-preview"),
    )

    @Test fun foundryProjectEndpoint() = assertEquals(
        "https://sags.services.ai.azure.com",
        n("https://sags.services.ai.azure.com/api/projects/sags-project"),
    )

    @Test fun cognitiveServicesHost() = assertEquals(
        "https://sags.cognitiveservices.azure.com",
        n("  https://sags.cognitiveservices.azure.com/  "),
    )
}
