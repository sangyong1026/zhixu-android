package site.sangyong.zhixu.ui.agent

import site.sangyong.zhixu.data.model.AgentUiContextPayload

data class SelectedUiContextChip(
    val payload: AgentUiContextPayload,
    val label: String,
    val defaultPrompt: String? = null
)
