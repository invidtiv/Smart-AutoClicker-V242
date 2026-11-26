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
package com.buzbuz.smartautoclicker.core.processing.tests

import android.os.Build

import androidx.test.ext.junit.runners.AndroidJUnit4

import com.buzbuz.smartautoclicker.core.base.identifier.Identifier
import com.buzbuz.smartautoclicker.core.domain.model.AND
import com.buzbuz.smartautoclicker.core.domain.model.event.TriggerEvent
import com.buzbuz.smartautoclicker.core.processing.data.processor.state.EventsState
import com.buzbuz.smartautoclicker.core.processing.utils.ProcessingData

import org.junit.Assert
import org.junit.Test
import org.junit.runner.RunWith

import org.robolectric.annotation.Config

/** Test the [EventsState] class. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [Build.VERSION_CODES.Q])
class ScenarioStateTests {

    @Test
    fun all_events_enabled_on_start() {
        val eventList = listOf(
            ProcessingData.newEvent(id = 1L, enableOnStart = true),
            ProcessingData.newEvent(id = 2L, enableOnStart = true),
            ProcessingData.newEvent(id = 3L, enableOnStart = true),
        )

        val scenarioState = EventsState(eventList, emptyList())

        Assert.assertFalse("All events should be enabled", scenarioState.areAllScreenEventsDisabled())
        eventList.forEach { event ->
            Assert.assertTrue("Event ${event.getDatabaseId()} should be enabled", scenarioState.isEventEnabled(event.getDatabaseId()))
        }
    }

    @Test
    fun all_events_disabled_on_start() {
        val eventList = listOf(
            ProcessingData.newEvent(id = 1L, enableOnStart = false),
            ProcessingData.newEvent(id = 2L, enableOnStart = false),
            ProcessingData.newEvent(id = 3L, enableOnStart = false),
        )

        val scenarioState = EventsState(eventList, emptyList())

        Assert.assertTrue("All events should be disabled", scenarioState.areAllScreenEventsDisabled())
    }

    @Test
    fun mixed_events_enabled_disabled_on_start() {
        val enabledEvent = ProcessingData.newEvent(id = 2L, enableOnStart = true)
        val eventList = listOf(
            ProcessingData.newEvent(id = 1L, enableOnStart = false),
            enabledEvent,
            ProcessingData.newEvent(id = 3L, enableOnStart = false),
        )

        val scenarioState = EventsState(eventList, emptyList())

        Assert.assertFalse("All events should not be disabled", scenarioState.areAllScreenEventsDisabled())
        Assert.assertTrue("Event ${enabledEvent.getDatabaseId()} should be enabled", scenarioState.isEventEnabled(enabledEvent.getDatabaseId()))
        Assert.assertFalse("Event 1 should be disabled", scenarioState.isEventEnabled(1L))
        Assert.assertFalse("Event 3 should be disabled", scenarioState.isEventEnabled(3L))
    }

    @Test
    fun change_state_enabled_from_disabled() {
        val changingEvent = ProcessingData.newEvent(id = 2L, enableOnStart = false)
        val eventList = listOf(
            ProcessingData.newEvent(id = 1L, enableOnStart = false),
            changingEvent,
            ProcessingData.newEvent(id = 3L, enableOnStart = false),
        )

        val scenarioState = EventsState(eventList, emptyList()).apply {
            enableEvent(changingEvent.getDatabaseId())
        }

        Assert.assertTrue("Event not enabled", scenarioState.isEventEnabled(changingEvent.getDatabaseId()))
    }

    @Test
    fun change_state_enabled_from_enabled() {
        val changingEvent = ProcessingData.newEvent(id = 2L, enableOnStart = true)
        val eventList = listOf(
            ProcessingData.newEvent(id = 1L, enableOnStart = false),
            changingEvent,
            ProcessingData.newEvent(id = 3L, enableOnStart = false),
        )

        val scenarioState = EventsState(eventList, emptyList()).apply {
            enableEvent(changingEvent.getDatabaseId())
        }

        Assert.assertTrue("Event not enabled", scenarioState.isEventEnabled(changingEvent.getDatabaseId()))
    }

    @Test
    fun change_state_disabled_from_enabled() {
        val changingEvent = ProcessingData.newEvent(id = 2L, enableOnStart = true)
        val eventList = listOf(
            ProcessingData.newEvent(id = 1L, enableOnStart = false),
            changingEvent,
            ProcessingData.newEvent(id = 3L, enableOnStart = false),
        )

        val scenarioState = EventsState(eventList, emptyList()).apply {
            disableEvent(changingEvent.getDatabaseId())
        }

        Assert.assertFalse("Event should not be enabled", scenarioState.isEventEnabled(changingEvent.getDatabaseId()))
    }

    @Test
    fun change_state_disabled_from_disabled() {
        val changingEvent = ProcessingData.newEvent(id = 2L, enableOnStart = false)
        val eventList = listOf(
            ProcessingData.newEvent(id = 1L, enableOnStart = false),
            changingEvent,
            ProcessingData.newEvent(id = 3L, enableOnStart = false),
        )

        val scenarioState = EventsState(eventList, emptyList()).apply {
            disableEvent(changingEvent.getDatabaseId())
        }

        Assert.assertFalse("Event should not be enabled", scenarioState.isEventEnabled(changingEvent.getDatabaseId()))
    }

    @Test
    fun change_state_toggle_from_enabled() {
        val changingEvent = ProcessingData.newEvent(id = 2L, enableOnStart = true)
        val eventList = listOf(
            ProcessingData.newEvent(id = 1L, enableOnStart = false),
            changingEvent,
            ProcessingData.newEvent(id = 3L, enableOnStart = false),
        )

        val scenarioState = EventsState(eventList, emptyList()).apply {
            toggleEvent(changingEvent.getDatabaseId())
        }

        Assert.assertFalse("Event should not be enabled", scenarioState.isEventEnabled(changingEvent.getDatabaseId()))
    }

    @Test
    fun change_state_toggle_from_disabled() {
        val changingEvent = ProcessingData.newEvent(id = 2L, enableOnStart = false)
        val eventList = listOf(
            ProcessingData.newEvent(id = 1L, enableOnStart = false),
            changingEvent,
            ProcessingData.newEvent(id = 3L, enableOnStart = false),
        )

        val scenarioState = EventsState(eventList, emptyList()).apply {
            toggleEvent(changingEvent.getDatabaseId())
        }

        Assert.assertTrue("Event not enabled", scenarioState.isEventEnabled(changingEvent.getDatabaseId()))
    }

    @Test
    fun suspend_all_except_disables_others_and_keeps_kept() {
        val scenarioState = EventsState(
            listOf(
                ProcessingData.newEvent(id = 1L, enableOnStart = true),
                ProcessingData.newEvent(id = 2L, enableOnStart = true),
                ProcessingData.newEvent(id = 3L, enableOnStart = true, scenarioId = 10L),
            ),
            listOf(newTriggerEvent(id = 4L, enableOnStart = true)),
        )

        scenarioState.suspendAllExcept(setOf(3L))

        Assert.assertFalse("Suspended event 1 should not be enabled", scenarioState.isEventEnabled(1L))
        Assert.assertFalse("Suspended event 2 should not be enabled", scenarioState.isEventEnabled(2L))
        Assert.assertFalse("Suspended trigger 4 should not be enabled", scenarioState.isEventEnabled(4L))
        Assert.assertTrue("Kept event 3 should be enabled", scenarioState.isEventEnabled(3L))
    }

    @Test
    fun restore_suspended_brings_back_only_the_remembered_set() {
        val scenarioState = EventsState(
            listOf(
                ProcessingData.newEvent(id = 1L, enableOnStart = true),
                ProcessingData.newEvent(id = 2L, enableOnStart = false),
                ProcessingData.newEvent(id = 3L, enableOnStart = false, scenarioId = 10L),
            ),
            listOf(newTriggerEvent(id = 4L, enableOnStart = true)),
        )

        scenarioState.suspendAllExcept(setOf(3L))
        scenarioState.enableEvent(3L)
        scenarioState.restoreSuspended()

        Assert.assertTrue("Event 1 should be restored", scenarioState.isEventEnabled(1L))
        Assert.assertFalse("Event 2 was disabled before, should stay disabled", scenarioState.isEventEnabled(2L))
        Assert.assertTrue("Trigger 4 should be restored", scenarioState.isEventEnabled(4L))
        Assert.assertTrue("Kept event 3 is not touched by the restore", scenarioState.isEventEnabled(3L))
    }

    @Test
    fun enabling_suspended_event_changes_restore_set_not_live_set() {
        val scenarioState = EventsState(
            listOf(
                ProcessingData.newEvent(id = 1L, enableOnStart = true),
                ProcessingData.newEvent(id = 2L, enableOnStart = false),
                ProcessingData.newEvent(id = 3L, enableOnStart = true, scenarioId = 10L),
            ),
            emptyList(),
        )

        scenarioState.suspendAllExcept(setOf(3L))
        scenarioState.enableEvent(2L)
        scenarioState.disableEvent(1L)

        Assert.assertFalse("Suspended event 2 must stay disabled while suspended", scenarioState.isEventEnabled(2L))

        scenarioState.restoreSuspended()
        Assert.assertFalse("Event 1 was disabled while suspended", scenarioState.isEventEnabled(1L))
        Assert.assertTrue("Event 2 was enabled while suspended", scenarioState.isEventEnabled(2L))
    }

    @Test
    fun toggling_suspended_event_flips_its_restore_state() {
        val scenarioState = EventsState(
            listOf(
                ProcessingData.newEvent(id = 1L, enableOnStart = true),
                ProcessingData.newEvent(id = 2L, enableOnStart = false),
                ProcessingData.newEvent(id = 3L, enableOnStart = true, scenarioId = 10L),
            ),
            emptyList(),
        )

        scenarioState.suspendAllExcept(setOf(3L))
        scenarioState.toggleEvent(1L)
        scenarioState.toggleEvent(2L)
        scenarioState.restoreSuspended()

        Assert.assertFalse(scenarioState.isEventEnabled(1L))
        Assert.assertTrue(scenarioState.isEventEnabled(2L))
    }

    @Test
    fun restore_without_suspend_does_nothing() {
        val scenarioState = EventsState(
            listOf(
                ProcessingData.newEvent(id = 1L, enableOnStart = true),
                ProcessingData.newEvent(id = 2L, enableOnStart = false),
            ),
            emptyList(),
        )

        scenarioState.restoreSuspended()

        Assert.assertTrue(scenarioState.isEventEnabled(1L))
        Assert.assertFalse(scenarioState.isEventEnabled(2L))
    }

    @Test
    fun scoped_enable_all_touches_only_the_scenario_events() {
        val scenarioState = EventsState(
            listOf(
                ProcessingData.newEvent(id = 1L, enableOnStart = false),
                ProcessingData.newEvent(id = 2L, enableOnStart = false, scenarioId = 10L),
            ),
            listOf(newTriggerEvent(id = 3L, enableOnStart = false, scenarioId = 10L)),
        )

        scenarioState.enableAll(10L)

        Assert.assertFalse(scenarioState.isEventEnabled(1L))
        Assert.assertTrue(scenarioState.isEventEnabled(2L))
        Assert.assertTrue(scenarioState.isEventEnabled(3L))
    }

    @Test
    fun scoped_disable_all_touches_only_the_scenario_events() {
        val scenarioState = EventsState(
            listOf(
                ProcessingData.newEvent(id = 1L, enableOnStart = true),
                ProcessingData.newEvent(id = 2L, enableOnStart = true, scenarioId = 10L),
            ),
            listOf(newTriggerEvent(id = 3L, enableOnStart = true, scenarioId = 10L)),
        )

        scenarioState.disableAll(10L)

        Assert.assertTrue(scenarioState.isEventEnabled(1L))
        Assert.assertFalse(scenarioState.isEventEnabled(2L))
        Assert.assertFalse(scenarioState.isEventEnabled(3L))
    }

    @Test
    fun scoped_toggle_all_touches_only_the_scenario_events() {
        val scenarioState = EventsState(
            listOf(
                ProcessingData.newEvent(id = 1L, enableOnStart = true),
                ProcessingData.newEvent(id = 2L, enableOnStart = true, scenarioId = 10L),
                ProcessingData.newEvent(id = 3L, enableOnStart = false, scenarioId = 10L),
            ),
            emptyList(),
        )

        scenarioState.toggleAll(10L)

        Assert.assertTrue(scenarioState.isEventEnabled(1L))
        Assert.assertFalse(scenarioState.isEventEnabled(2L))
        Assert.assertTrue(scenarioState.isEventEnabled(3L))
    }

    @Test
    fun unscoped_toggle_all_still_touches_everything() {
        val scenarioState = EventsState(
            listOf(
                ProcessingData.newEvent(id = 1L, enableOnStart = true),
                ProcessingData.newEvent(id = 2L, enableOnStart = false, scenarioId = 10L),
            ),
            emptyList(),
        )

        scenarioState.toggleAll()

        Assert.assertFalse(scenarioState.isEventEnabled(1L))
        Assert.assertTrue(scenarioState.isEventEnabled(2L))
    }

    private fun newTriggerEvent(id: Long, enableOnStart: Boolean, scenarioId: Long = 1L) = TriggerEvent(
        id = Identifier(databaseId = id),
        scenarioId = Identifier(databaseId = scenarioId),
        name = "Trigger",
        conditionOperator = AND,
        enabledOnStart = enableOnStart,
    )
}