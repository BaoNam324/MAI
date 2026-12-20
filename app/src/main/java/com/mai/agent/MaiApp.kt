package com.mai.agent

import android.app.Application
import com.mai.agent.ai.AiProviderRegistry

class MaiApp : Application() {
    val providerRegistry: AiProviderRegistry = AiProviderRegistry()
}
