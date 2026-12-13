package com.nosih.core.cap.transcribe

import com.nosih.core.tool.AgentTool

internal object TranscribeGroup {
    val tools: List<AgentTool> = listOf(AudioTranscribe)
}
