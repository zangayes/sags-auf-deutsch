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

class DeploymentNameTest {
    private fun f(s: String) = com.sags.german.data.Store.fixDeployment(s)
    @Test fun missingHyphen() = assertEquals("gpt-4.1-mini", f("gpt4.1-mini"))
    @Test fun alreadyRight() = assertEquals("gpt-4.1-mini", f("gpt-4.1-mini"))
    @Test fun spacesAndCase() = assertEquals("gpt-4o-mini", f(" GPT4o-mini "))
    @Test fun otherModelsUntouched() = assertEquals("DeepSeek-V3", f("DeepSeek-V3"))
}
