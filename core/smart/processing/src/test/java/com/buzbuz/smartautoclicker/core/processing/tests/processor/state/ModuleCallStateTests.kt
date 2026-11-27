/*
 * Copyright (C) 2024 Kevin Buzeau
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 * GNU General Public License for more details.
 *
 * You should have received a copy of the GNU General Public License
 * along with this program.  If not, see <http://www.gnu.org/licenses/>.
 */
package com.buzbuz.smartautoclicker.core.processing.tests.processor.state

import android.content.Context
import android.os.Build

import androidx.test.ext.junit.runners.AndroidJUnit4

import com.buzbuz.smartautoclicker.core.base.identifier.Identifier
import com.buzbuz.smartautoclicker.core.common.actions.AndroidActionExecutor
import com.buzbuz.smartautoclicker.core.domain.model.AND
import com.buzbuz.smartautoclicker.core.domain.model.action.ToggleEvent
import com.buzbuz.smartautoclicker.core.domain.model.action.toggleevent.EventToggle
import com.buzbuz.smartautoclicker.core.domain.model.condition.TriggerCondition
import com.buzbuz.smartautoclicker.core.domain.model.counter.Counter
import com.buzbuz.smartautoclicker.core.domain.model.event.Event
import com.buzbuz.smartautoclicker.core.domain.model.event.ScreenEvent
import com.buzbuz.smartautoclicker.core.domain.model.event.TriggerEvent
import com.buzbuz.smartautoclicker.core.processing.data.assembly.LoadedModule
import com.buzbuz.smartautoclicker.core.processing.data.processor.actions.ActionExecutor
import com.buzbuz.smartautoclicker.core.processing.data.processor.state.ProcessingState
import com.buzbuz.smartautoclicker.core.processing.domain.SmartProcessingListener
import com.buzbuz.smartautoclicker.core.processing.utils.ProcessingData

import kotlinx.coroutines.runBlocking

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import org.junit.runner.RunWith
import org.mockito.Mockito.mock
import org.mockito.Mockito.times
import org.mockito.Mockito.verify
import org.robolectric.annotation.Config

/** Tests the module call state handled by [ProcessingState]: call counter, host pause and scoped toggle all. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [Build.VERSION_CODES.Q])
class ModuleCallStateTests {

    private companion object {
        const val HOST_ID = 1L
        const val MODULE_ID = 10L
        const val MODULE_B_ID = 20L

        const val CALL = "call"
        const val CALL_B = "callB"

        // Host: 1 enabled, 2 disabled, trigger 3 enabled
        const val HOST_ENABLED = 1L
        const val HOST_DISABLED = 2L
        const val HOST_TRIGGER = 3L

        // Module: 11 entry, 12 other. Both disabled on start, as assembled for a module with a call counter.
        const val MODULE_ENTRY = 11L
        const val MODULE_OTHER = 12L

        const val MODULE_B_ENTRY = 21L

        const val TIMER_CONDITION_ID = 300L
    }

    private fun hostScreenEvents(): List<ScreenEvent> = listOf(
        ProcessingData.newEvent(id = HOST_ENABLED, enableOnStart = true, scenarioId = HOST_ID),
        ProcessingData.newEvent(id = HOST_DISABLED, enableOnStart = false, scenarioId = HOST_ID),
    )

    private fun moduleScreenEvents(): List<ScreenEvent> = listOf(
        ProcessingData.newEvent(id = MODULE_ENTRY, enableOnStart = false, scenarioId = MODULE_ID),
        ProcessingData.newEvent(id = MODULE_OTHER, enableOnStart = false, scenarioId = MODULE_ID),
    )

    private fun hostTrigger(withTimer: Boolean = false) = TriggerEvent(
        id = Identifier(databaseId = HOST_TRIGGER),
        scenarioId = Identifier(databaseId = HOST_ID),
        name = "HostTrigger",
        conditionOperator = AND,
        conditions = if (withTimer) listOf(
            TriggerCondition.OnTimerReached(
                id = Identifier(databaseId = TIMER_CONDITION_ID),
                eventId = Identifier(databaseId = HOST_TRIGGER),
                name = "Timer",
                durationMs = 60_000L,
                restartWhenReached = false,
            )
        ) else emptyList(),
        enabledOnStart = true,
    )

    private fun module(
        pauseHost: Boolean = true,
        entryIds: Set<Long> = setOf(MODULE_ENTRY),
    ) = LoadedModule(
        scenarioId = MODULE_ID,
        name = "Module",
        callCounter = CALL,
        pauseHost = pauseHost,
        eventIds = setOf(MODULE_ENTRY, MODULE_OTHER),
        entryEventIds = entryIds,
    )

    private fun moduleB() = LoadedModule(
        scenarioId = MODULE_B_ID,
        name = "ModuleB",
        callCounter = CALL_B,
        pauseHost = true,
        eventIds = setOf(MODULE_B_ENTRY),
        entryEventIds = setOf(MODULE_B_ENTRY),
    )

    private fun newState(
        modules: List<LoadedModule> = listOf(module()),
        callStartValue: Double = 0.0,
        extraScreenEvents: List<ScreenEvent> = emptyList(),
        withTimer: Boolean = false,
        listener: SmartProcessingListener? = null,
    ) = ProcessingState(
        screenEvents = hostScreenEvents() + moduleScreenEvents() + extraScreenEvents,
        triggerEvents = listOf(hostTrigger(withTimer)),
        counters = listOf(
            Counter(CALL, callStartValue, Identifier(databaseId = MODULE_ID)),
            Counter(CALL_B, 0.0, Identifier(databaseId = MODULE_B_ID)),
        ),
        progressListener = listener,
        modules = modules,
    )

    private fun ProcessingState.assertHostRunning() {
        assertTrue("Host event 1 should be enabled", isEventEnabled(HOST_ENABLED))
        assertFalse("Host event 2 should be disabled", isEventEnabled(HOST_DISABLED))
        assertTrue("Host trigger 3 should be enabled", isEventEnabled(HOST_TRIGGER))
    }

    private fun ProcessingState.assertHostPaused() {
        assertFalse("Host event 1 should be suspended", isEventEnabled(HOST_ENABLED))
        assertFalse("Host event 2 should be disabled", isEventEnabled(HOST_DISABLED))
        assertFalse("Host trigger 3 should be suspended", isEventEnabled(HOST_TRIGGER))
    }

    private fun ProcessingState.assertModuleStopped() {
        assertFalse("Module entry should be disabled", isEventEnabled(MODULE_ENTRY))
        assertFalse("Module other event should be disabled", isEventEnabled(MODULE_OTHER))
    }

    private fun toggleAllAction(actingEventId: Long, type: ToggleEvent.ToggleType) = ToggleEvent(
        id = Identifier(databaseId = 500L),
        eventId = Identifier(databaseId = actingEventId),
        priority = 0,
        toggleAll = true,
        toggleAllType = type,
    )

    private fun newActionExecutor(state: ProcessingState) =
        ActionExecutor(mock(AndroidActionExecutor::class.java), state, randomize = false)

    private fun Event.withActions(vararg actions: ToggleEvent): ScreenEvent =
        (this as ScreenEvent).copy(actions = actions.toList())

    @Test
    fun call_enables_entry_events_and_pauses_host() {
        val state = newState()
        state.assertHostRunning()

        state.setCounterValue(CALL, 1.0)

        assertTrue("Module entry should be enabled", state.isEventEnabled(MODULE_ENTRY))
        assertFalse("Non entry module event should stay disabled", state.isEventEnabled(MODULE_OTHER))
        state.assertHostPaused()
        assertEquals(1.0, state.getCounterValue(CALL)!!, 0.0)
    }

    @Test
    fun return_disables_module_and_restores_host_set() {
        val state = newState()
        state.setCounterValue(CALL, 1.0)
        state.enableEvent(MODULE_OTHER)

        state.setCounterValue(CALL, 0.0)

        state.assertModuleStopped()
        state.assertHostRunning()
    }

    @Test
    fun host_event_disabled_before_call_stays_disabled_after_return() {
        val state = newState()
        state.disableEvent(HOST_TRIGGER)

        state.setCounterValue(CALL, 1.0)
        state.setCounterValue(CALL, 0.0)

        assertTrue(state.isEventEnabled(HOST_ENABLED))
        assertFalse(state.isEventEnabled(HOST_DISABLED))
        assertFalse("Disabled before the call, should stay disabled", state.isEventEnabled(HOST_TRIGGER))
    }

    @Test
    fun call_without_pause_keeps_host_running() {
        val state = newState(modules = listOf(module(pauseHost = false)))

        state.setCounterValue(CALL, 1.0)

        assertTrue(state.isEventEnabled(MODULE_ENTRY))
        state.assertHostRunning()

        state.setCounterValue(CALL, 0.0)

        state.assertModuleStopped()
        state.assertHostRunning()
    }

    @Test
    fun second_paused_call_is_ignored_while_first_active() {
        val moduleBEvent = ProcessingData.newEvent(id = MODULE_B_ENTRY, enableOnStart = false, scenarioId = MODULE_B_ID)
        val state = newState(modules = listOf(module(), moduleB()), extraScreenEvents = listOf(moduleBEvent))

        state.setCounterValue(CALL, 1.0)
        state.setCounterValue(CALL_B, 1.0)

        assertEquals("Counter value is still stored", 1.0, state.getCounterValue(CALL_B)!!, 0.0)
        assertFalse("Second module should not be called", state.isEventEnabled(MODULE_B_ENTRY))
        assertTrue("First module keeps running", state.isEventEnabled(MODULE_ENTRY))
        state.assertHostPaused()

        state.setCounterValue(CALL, 0.0)

        state.assertHostRunning()
        state.assertModuleStopped()
        assertFalse("Ignored module stays stopped", state.isEventEnabled(MODULE_B_ENTRY))
    }

    @Test
    fun non_zero_start_value_calls_module_on_start() {
        val state = newState(callStartValue = 2.0)
        state.assertHostRunning()
        state.assertModuleStopped()

        state.onProcessingStarted(mock(Context::class.java))

        assertTrue(state.isEventEnabled(MODULE_ENTRY))
        state.assertHostPaused()

        state.setCounterValue(CALL, 0.0)
        state.assertHostRunning()
    }

    @Test
    fun module_with_no_enabled_event_auto_returns() {
        val state = newState()
        state.setCounterValue(CALL, 1.0)

        state.disableEvent(MODULE_ENTRY)

        assertEquals("Call counter should be reset", 0.0, state.getCounterValue(CALL)!!, 0.0)
        state.assertModuleStopped()
        state.assertHostRunning()
    }

    @Test
    fun call_of_module_without_entry_events_returns_at_once() {
        val state = newState(modules = listOf(module(entryIds = emptySet())))

        state.setCounterValue(CALL, 1.0)

        assertEquals(0.0, state.getCounterValue(CALL)!!, 0.0)
        state.assertModuleStopped()
        state.assertHostRunning()
    }

    @Test
    fun auto_return_does_not_loop_or_restore_twice() {
        val listener = mock(SmartProcessingListener::class.java)
        val state = newState(listener = listener)
        val hostEvent = hostScreenEvents().first { it.id.databaseId == HOST_ENABLED }

        state.setCounterValue(CALL, 1.0)
        state.enableEvent(MODULE_OTHER)
        state.disableAll(MODULE_ID)

        verify(listener, times(1)).onCounterValueChanged(CALL, 0.0, 1.0)
        verify(listener, times(1)).onCounterValueChanged(CALL, 1.0, 0.0)
        verify(listener, times(1)).onEventStateChanged(hostEvent, false)
        verify(listener, times(1)).onEventStateChanged(hostEvent, true)
        state.assertHostRunning()
        state.assertModuleStopped()

        // Further disables do nothing more
        state.disableEvent(MODULE_ENTRY)
        verify(listener, times(1)).onCounterValueChanged(CALL, 1.0, 0.0)
        verify(listener, times(1)).onEventStateChanged(hostEvent, true)
    }

    @Test
    fun run_does_not_stop_while_called_module_has_enabled_event() {
        val state = newState()

        state.setCounterValue(CALL, 1.0)
        assertFalse("Called module has an enabled event", state.areAllEventsDisabled())

        state.disableEvent(MODULE_ENTRY)
        assertFalse("Host should be restored before anyone can see everything disabled", state.areAllEventsDisabled())
    }

    @Test
    fun return_restores_host_timer_events_as_enabled() {
        val state = newState(withTimer = true)
        state.onProcessingStarted(mock(Context::class.java))
        assertNotNull(state.getTimerEndMs(TIMER_CONDITION_ID))

        state.setCounterValue(CALL, 1.0)
        assertNull("Suspended timer is stopped", state.getTimerEndMs(TIMER_CONDITION_ID))

        state.setCounterValue(CALL, 0.0)
        assertNotNull("Restored timer is restarted", state.getTimerEndMs(TIMER_CONDITION_ID))
    }

    @Test
    fun toggle_all_from_module_event_touches_only_module_events() {
        val state = newState()
        val executor = newActionExecutor(state)
        state.setCounterValue(CALL, 1.0)

        val actingEvent = moduleScreenEvents().first { it.id.databaseId == MODULE_ENTRY }
            .withActions(toggleAllAction(MODULE_ENTRY, ToggleEvent.ToggleType.TOGGLE))
        runBlocking { executor.executeActions(actingEvent) }

        assertFalse("Module entry toggled off", state.isEventEnabled(MODULE_ENTRY))
        assertTrue("Module other toggled on", state.isEventEnabled(MODULE_OTHER))
        assertEquals("Module still has an enabled event, no return", 1.0, state.getCounterValue(CALL)!!, 0.0)
        state.assertHostPaused()

        state.setCounterValue(CALL, 0.0)
        state.assertHostRunning()
    }

    @Test
    fun module_hand_over_in_one_toggle_action_does_not_return() {
        val state = newState()
        val executor = newActionExecutor(state)
        state.setCounterValue(CALL, 1.0)

        val handOver = ToggleEvent(
            id = Identifier(databaseId = 501L),
            eventId = Identifier(databaseId = MODULE_ENTRY),
            priority = 0,
            eventToggles = listOf(
                EventToggle(Identifier(databaseId = 600L), Identifier(databaseId = 501L),
                    Identifier(databaseId = MODULE_ENTRY), ToggleEvent.ToggleType.DISABLE),
                EventToggle(Identifier(databaseId = 601L), Identifier(databaseId = 501L),
                    Identifier(databaseId = MODULE_OTHER), ToggleEvent.ToggleType.ENABLE),
            ),
        )
        val actingEvent = moduleScreenEvents().first { it.id.databaseId == MODULE_ENTRY }.withActions(handOver)
        runBlocking { executor.executeActions(actingEvent) }

        assertEquals("Module is still called", 1.0, state.getCounterValue(CALL)!!, 0.0)
        assertFalse(state.isEventEnabled(MODULE_ENTRY))
        assertTrue(state.isEventEnabled(MODULE_OTHER))
        state.assertHostPaused()
    }

    @Test
    fun hand_over_across_two_toggle_actions_does_not_return_early() {
        val state = newState()
        state.setCounterValue(CALL, 1.0)

        runBlocking {
            state.batchEventChangesSuspending {
                state.disableEvent(MODULE_ENTRY)
                assertEquals("No return in the middle of the batch", 1.0, state.getCounterValue(CALL)!!, 0.0)
                state.enableEvent(MODULE_OTHER)
            }
        }

        assertEquals("Module is still called", 1.0, state.getCounterValue(CALL)!!, 0.0)
        assertFalse(state.isEventEnabled(MODULE_ENTRY))
        assertTrue(state.isEventEnabled(MODULE_OTHER))
        state.assertHostPaused()

        state.setCounterValue(CALL, 0.0)

        state.assertModuleStopped()
        state.assertHostRunning()
    }

    @Test
    fun batch_runs_pending_check_when_block_throws() {
        val state = newState()
        state.setCounterValue(CALL, 1.0)

        try {
            runBlocking {
                state.batchEventChangesSuspending {
                    state.disableEvent(MODULE_ENTRY)
                    throw IllegalStateException("Boom")
                }
            }
            fail("The exception should propagate")
        } catch (_: IllegalStateException) {
            // Expected
        }

        assertEquals("Module should have returned", 0.0, state.getCounterValue(CALL)!!, 0.0)
        state.assertModuleStopped()
        state.assertHostRunning()
    }

    @Test
    fun non_pausing_module_left_empty_returns_when_pausing_module_returns() {
        val moduleBEvent = ProcessingData.newEvent(id = MODULE_B_ENTRY, enableOnStart = false, scenarioId = MODULE_B_ID)
        val nonPausingB = moduleB().copy(pauseHost = false)
        val state = newState(modules = listOf(module(), nonPausingB), extraScreenEvents = listOf(moduleBEvent))

        state.setCounterValue(CALL_B, 1.0)
        assertTrue(state.isEventEnabled(MODULE_B_ENTRY))

        state.setCounterValue(CALL, 1.0)
        state.assertHostPaused()
        // Suspended with the host, so B is not stuck, and this edit only changes what comes back
        state.disableEvent(MODULE_B_ENTRY)
        assertEquals("B is not stuck during the pause", 1.0, state.getCounterValue(CALL_B)!!, 0.0)

        state.setCounterValue(CALL, 0.0)

        assertEquals("B has nothing enabled, it should return", 0.0, state.getCounterValue(CALL_B)!!, 0.0)
        assertFalse(state.isEventEnabled(MODULE_B_ENTRY))
        state.assertModuleStopped()
        state.assertHostRunning()
    }

    @Test
    fun toggle_all_from_host_event_touches_only_host_events() {
        val state = newState()
        val executor = newActionExecutor(state)

        val actingEvent = hostScreenEvents().first { it.id.databaseId == HOST_ENABLED }
            .withActions(toggleAllAction(HOST_ENABLED, ToggleEvent.ToggleType.ENABLE))
        runBlocking { executor.executeActions(actingEvent) }

        assertTrue(state.isEventEnabled(HOST_ENABLED))
        assertTrue(state.isEventEnabled(HOST_DISABLED))
        assertTrue(state.isEventEnabled(HOST_TRIGGER))
        state.assertModuleStopped()
    }

    @Test
    fun no_modules_toggle_all_affects_everything_as_before() {
        val state = ProcessingState(
            screenEvents = hostScreenEvents(),
            triggerEvents = listOf(hostTrigger()),
            counters = emptyList(),
            progressListener = null,
        )
        val executor = newActionExecutor(state)
        val actingEvent = hostScreenEvents().first { it.id.databaseId == HOST_ENABLED }

        runBlocking { executor.executeActions(actingEvent.withActions(toggleAllAction(HOST_ENABLED, ToggleEvent.ToggleType.TOGGLE))) }
        assertFalse(state.isEventEnabled(HOST_ENABLED))
        assertTrue(state.isEventEnabled(HOST_DISABLED))
        assertFalse(state.isEventEnabled(HOST_TRIGGER))

        runBlocking { executor.executeActions(actingEvent.withActions(toggleAllAction(HOST_ENABLED, ToggleEvent.ToggleType.DISABLE))) }
        assertTrue(state.areAllEventsDisabled())

        runBlocking { executor.executeActions(actingEvent.withActions(toggleAllAction(HOST_ENABLED, ToggleEvent.ToggleType.ENABLE))) }
        assertTrue(state.isEventEnabled(HOST_ENABLED))
        assertTrue(state.isEventEnabled(HOST_DISABLED))
        assertTrue(state.isEventEnabled(HOST_TRIGGER))
    }
}
