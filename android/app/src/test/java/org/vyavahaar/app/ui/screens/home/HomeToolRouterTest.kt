package org.vyavahaar.app.ui.screens.home

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.vyavahaar.app.data.remote.AllowlistedToolCallDto

class HomeToolRouterTest {

    private fun createHandlers(invocations: MutableList<String>): HomeToolHandlers {
        return HomeToolHandlers(
            onNavigateToEvents = { invocations.add("events_list") },
            onExecuteEventsRsvp = { invocations.add("events_rsvp:${it.parameters["category"]}") },
            onLaunchCabRide = { invocations.add("transport_book:CAB") },
            onNavigateToTransport = { invocations.add("transport_book:TRANSPORT_SCREEN") },
            onExecuteTransportStatus = { invocations.add("transport_status") },
            onNavigateToPrescriptions = { invocations.add("medicine_search") },
            onNavigateToContacts = { invocations.add("call_caregiver") },
            onOpenSosConfirmation = { invocations.add("sos_trigger") }
        )
    }

    @Test
    fun allowlistContainsExactSevenCanonicalTools() {
        assertEquals(
            setOf(
                "events_list",
                "events_rsvp",
                "transport_book",
                "transport_status",
                "medicine_search",
                "call_caregiver",
                "sos_trigger"
            ),
            HomeToolRouter.ALLOWED_TOOL_NAMES
        )
    }

    @Test
    fun routesAllSevenCanonicalToolsProperly() {
        val invocations = mutableListOf<String>()
        val handlers = createHandlers(invocations)

        assertEquals(
            ToolExecutionResult.Success,
            HomeToolRouter.execute(AllowlistedToolCallDto("events_list"), handlers)
        )
        assertEquals(
            ToolExecutionResult.PendingAsync,
            HomeToolRouter.execute(
                AllowlistedToolCallDto("events_rsvp", mapOf("category" to "Satsang")),
                handlers
            )
        )
        assertEquals(
            ToolExecutionResult.Success,
            HomeToolRouter.execute(
                AllowlistedToolCallDto("transport_book", mapOf("request_type" to "CAB")),
                handlers
            )
        )
        assertEquals(
            ToolExecutionResult.Success,
            HomeToolRouter.execute(
                AllowlistedToolCallDto("transport_book", mapOf("request_type" to "AMBULANCE")),
                handlers
            )
        )
        assertEquals(
            ToolExecutionResult.PendingAsync,
            HomeToolRouter.execute(AllowlistedToolCallDto("transport_status"), handlers)
        )
        assertEquals(
            ToolExecutionResult.Success,
            HomeToolRouter.execute(AllowlistedToolCallDto("medicine_search"), handlers)
        )
        assertEquals(
            ToolExecutionResult.Success,
            HomeToolRouter.execute(AllowlistedToolCallDto("call_caregiver"), handlers)
        )
        assertEquals(
            ToolExecutionResult.Success,
            HomeToolRouter.execute(AllowlistedToolCallDto("sos_trigger"), handlers)
        )

        assertEquals(
            listOf(
                "events_list",
                "events_rsvp:Satsang",
                "transport_book:CAB",
                "transport_book:TRANSPORT_SCREEN",
                "transport_status",
                "medicine_search",
                "call_caregiver",
                "sos_trigger"
            ),
            invocations
        )
    }

    @Test
    fun rejectsArbitraryAndLegacyToolNamesWithoutInvokingHandlers() {
        val invocations = mutableListOf<String>()
        val handlers = createHandlers(invocations)

        val rejectedTools = listOf(
            "delete_everything",
            "search_events",
            "request_ride",
            "send_sos_alert",
            "navigate_to_screen",
            "change_accessibility_settings"
        )

        for (tool in rejectedTools) {
            val result = HomeToolRouter.execute(AllowlistedToolCallDto(tool), handlers)
            assertTrue("Expected Failure for $tool", result is ToolExecutionResult.Failure)
        }

        assertTrue("No handler should run for rejected tools", invocations.isEmpty())
    }

    @Test
    fun returnsFailureWhenHandlerThrows() {
        val handlers = HomeToolHandlers(
            onNavigateToEvents = { throw IllegalStateException("Nav failed") },
            onExecuteEventsRsvp = {},
            onLaunchCabRide = {},
            onNavigateToTransport = {},
            onExecuteTransportStatus = {},
            onNavigateToPrescriptions = {},
            onNavigateToContacts = {},
            onOpenSosConfirmation = {}
        )

        val result = HomeToolRouter.execute(AllowlistedToolCallDto("events_list"), handlers)
        assertTrue(result is ToolExecutionResult.Failure)
        assertEquals("Nav failed", (result as ToolExecutionResult.Failure).reason)
    }
}
