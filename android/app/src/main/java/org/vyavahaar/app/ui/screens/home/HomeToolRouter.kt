package org.vyavahaar.app.ui.screens.home

import org.vyavahaar.app.data.remote.AllowlistedToolCallDto

sealed class ToolExecutionResult {
    data object Success : ToolExecutionResult()
    data class Failure(val reason: String) : ToolExecutionResult()
}

data class HomeToolHandlers(
    val onNavigateToEvents: () -> Unit,
    val onLaunchCabRide: () -> Unit,
    val onNavigateToTransport: () -> Unit,
    val onNavigateToAppointments: () -> Unit,
    val onNavigateToPrescriptions: () -> Unit,
    val onNavigateToContacts: () -> Unit,
    val onNavigateToSettings: () -> Unit,
    val onOpenSosConfirmation: () -> Unit
)

object HomeToolRouter {

    fun execute(
        toolCall: AllowlistedToolCallDto,
        handlers: HomeToolHandlers
    ): ToolExecutionResult {
        return try {
            when (toolCall.toolName) {
                "search_events" -> {
                    handlers.onNavigateToEvents()
                    ToolExecutionResult.Success
                }
                "request_ride" -> {
                    val requestType = toolCall.parameters["request_type"]?.toString()
                    if (requestType == "CAB") {
                        handlers.onLaunchCabRide()
                    } else {
                        handlers.onNavigateToTransport()
                    }
                    ToolExecutionResult.Success
                }
                "schedule_appointment" -> {
                    handlers.onNavigateToAppointments()
                    ToolExecutionResult.Success
                }
                "scan_prescription", "search_medicine_information" -> {
                    handlers.onNavigateToPrescriptions()
                    ToolExecutionResult.Success
                }
                "start_call" -> {
                    handlers.onNavigateToContacts()
                    ToolExecutionResult.Success
                }
                "change_accessibility_settings" -> {
                    handlers.onNavigateToSettings()
                    ToolExecutionResult.Success
                }
                "send_sos_alert" -> {
                    handlers.onOpenSosConfirmation()
                    ToolExecutionResult.Success
                }
                "navigate_to_screen" -> {
                    val screen = toolCall.parameters["screen"]?.toString()?.uppercase()
                    val action = toolCall.parameters["action"]?.toString()?.uppercase()
                    when {
                        screen == "HOME" -> ToolExecutionResult.Success
                        screen == "EVENTS" -> {
                            handlers.onNavigateToEvents()
                            ToolExecutionResult.Success
                        }
                        screen == "TRANSPORT" -> {
                            handlers.onNavigateToTransport()
                            ToolExecutionResult.Success
                        }
                        screen == "APPOINTMENTS" -> {
                            handlers.onNavigateToAppointments()
                            ToolExecutionResult.Success
                        }
                        screen == "PRESCRIPTIONS" -> {
                            handlers.onNavigateToPrescriptions()
                            ToolExecutionResult.Success
                        }
                        screen == "CONTACTS" -> {
                            handlers.onNavigateToContacts()
                            ToolExecutionResult.Success
                        }
                        screen == "SETTINGS" -> {
                            handlers.onNavigateToSettings()
                            ToolExecutionResult.Success
                        }
                        action == "CONFIRM_PENDING" -> ToolExecutionResult.Failure(
                            "No pending action to confirm."
                        )
                        else -> ToolExecutionResult.Failure(
                            "Unsupported navigation target."
                        )
                    }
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
