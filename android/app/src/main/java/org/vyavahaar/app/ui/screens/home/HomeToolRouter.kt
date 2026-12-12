package org.vyavahaar.app.ui.screens.home

import org.vyavahaar.app.data.remote.AllowlistedToolCallDto

sealed class ToolExecutionResult {
    data object Success : ToolExecutionResult()
    data object PendingAsync : ToolExecutionResult()
    data class Failure(val reason: String) : ToolExecutionResult()
}

data class HomeToolHandlers(
    val onNavigateToEvents: () -> Unit,
    val onExecuteEventsRsvp: (AllowlistedToolCallDto) -> Unit,
    val onLaunchCabRide: () -> Unit,
    val onNavigateToTransport: () -> Unit,
    val onExecuteTransportStatus: (AllowlistedToolCallDto) -> Unit,
    val onNavigateToPrescriptions: () -> Unit,
    val onNavigateToContacts: () -> Unit,
    val onOpenSosConfirmation: () -> Unit
)

object HomeToolRouter {

    val ALLOWED_TOOL_NAMES: Set<String> = setOf(
        "events_list",
        "events_rsvp",
        "transport_book",
        "transport_status",
        "medicine_search",
        "call_caregiver",
        "sos_trigger"
    )

    fun execute(
        toolCall: AllowlistedToolCallDto,
        handlers: HomeToolHandlers
    ): ToolExecutionResult {
        if (toolCall.toolName !in ALLOWED_TOOL_NAMES) {
            return ToolExecutionResult.Failure("Unsupported tool: ${toolCall.toolName}")
        }

        return try {
            when (toolCall.toolName) {
                "events_list" -> {
                    handlers.onNavigateToEvents()
                    ToolExecutionResult.Success
                }
                "events_rsvp" -> {
                    handlers.onExecuteEventsRsvp(toolCall)
                    ToolExecutionResult.PendingAsync
                }
                "transport_book" -> {
                    val requestType = toolCall.parameters["request_type"]?.toString()?.uppercase()
                    if (requestType == "CAB") {
                        handlers.onLaunchCabRide()
                    } else {
                        handlers.onNavigateToTransport()
                    }
                    ToolExecutionResult.Success
                }
                "transport_status" -> {
                    handlers.onExecuteTransportStatus(toolCall)
                    ToolExecutionResult.PendingAsync
                }
                "medicine_search" -> {
                    handlers.onNavigateToPrescriptions()
                    ToolExecutionResult.Success
                }
                "call_caregiver" -> {
                    handlers.onNavigateToContacts()
                    ToolExecutionResult.Success
                }
                "sos_trigger" -> {
                    handlers.onOpenSosConfirmation()
                    ToolExecutionResult.Success
                }
                else -> ToolExecutionResult.Failure(
                    "Unsupported tool: ${toolCall.toolName}"
                )
            }
        } catch (e: Exception) {
            ToolExecutionResult.Failure(e.localizedMessage ?: "Tool execution failed")
        }
    }
}
