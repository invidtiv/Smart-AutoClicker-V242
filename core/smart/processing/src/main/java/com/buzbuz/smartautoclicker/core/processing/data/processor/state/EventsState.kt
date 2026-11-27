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
package com.buzbuz.smartautoclicker.core.processing.data.processor.state

import android.util.Log

import com.buzbuz.smartautoclicker.core.base.interfaces.sortedByPriority
import com.buzbuz.smartautoclicker.core.domain.model.event.Event
import com.buzbuz.smartautoclicker.core.domain.model.event.ScreenEvent
import com.buzbuz.smartautoclicker.core.domain.model.event.TriggerEvent

interface IEventsState {

    fun isEventEnabled(eventId: Long): Boolean
    fun areAllEventsDisabled(): Boolean
    fun areAllScreenEventsDisabled(): Boolean
    fun areAllTriggerEventsDisabled(): Boolean

    fun getScreenEvents(): Collection<ScreenEvent>
    fun getTriggerEvents(): Collection<TriggerEvent>

    fun enableAll()
    fun enableEvent(eventId: Long)
    fun disableAll()
    fun disableEvent(eventId: Long)
    fun toggleAll()
    fun toggleEvent(eventId: Long)

    /** Enable all events whose scenario database id is [scenarioId]. */
    fun enableAll(scenarioId: Long)
    /** Disable all events whose scenario database id is [scenarioId]. */
    fun disableAll(scenarioId: Long)
    /** Toggle all events whose scenario database id is [scenarioId]. */
    fun toggleAll(scenarioId: Long)

    /**
     * Suspend every event whose id is not in [keepIds]: the enabled ones are remembered, then all of them are
     * disabled. While suspended, enabling, disabling or toggling one of those events only changes what
     * [restoreSuspended] brings back; the event itself stays disabled.
     * Ignored if a suspension is already active.
     */
    fun suspendAllExcept(keepIds: Set<Long>)
    /** End the suspension: enable the remembered events. Does nothing if no suspension is active. */
    fun restoreSuspended()

    fun setEventStateListener(listener: EventStateListener)
}

interface EventStateListener {
    fun onEventEnabled(event: Event)
    fun onEventDisabled(event: Event)
}

/**
 * Handle the state of the scenario events.
 *
 * Maintains two maps:
 *  - the enabled events map: those are the events that will be processed.
 *  - the disabled events map: those are the events that will be skipped.
 * Handles the ToggleEvent actions and move the events between those maps accordingly.
 *
 * A suspension ([suspendAllExcept]) disables a set of events and remembers which of them were enabled; while it is
 * active, changes to a suspended event only edit that remembered set, which [restoreSuspended] enables again.
 */
internal class EventsState(
    screenEvents: List<ScreenEvent>,
    triggerEvents: List<TriggerEvent>,
) : IEventsState {

    /** Monitor the state of all image events. */
    private val screenEventList: EventList<ScreenEvent> = EventList(screenEvents)
    /** Monitor the state of all trigger events. */
    private val triggerEventList: EventList<TriggerEvent> = EventList(triggerEvents)

    override fun setEventStateListener(listener: EventStateListener) {
        triggerEventList.eventEnabledListener = listener
        screenEventList.eventEnabledListener = listener
    }

    override fun isEventEnabled(eventId: Long): Boolean =
        triggerEventList.isEventEnabled(eventId) || screenEventList.isEventEnabled(eventId)

    override fun areAllEventsDisabled(): Boolean =
        screenEventList.areAllEventsDisabled() && triggerEventList.areAllEventsDisabled()

    override fun areAllScreenEventsDisabled(): Boolean =
        screenEventList.areAllEventsDisabled()

    override fun getScreenEvents(): Collection<ScreenEvent> =
        screenEventList.getEvents().sortedByPriority()

    override fun areAllTriggerEventsDisabled(): Boolean =
        triggerEventList.areAllEventsDisabled()

    override fun getTriggerEvents(): Collection<TriggerEvent> =
        triggerEventList.getEvents().toList()

    /**
     * The active suspension, if any.
     * @param scope ids of the suspended events: every event of this state not kept by [suspendAllExcept].
     * @param remembered ids of the suspended events that [restoreSuspended] will enable.
     */
    private class Suspension(val scope: Set<Long>, val remembered: MutableSet<Long>)

    private var suspension: Suspension? = null

    /**
     * @return true if the event is suspended and will be enabled when the suspension ends. Such an event is not
     * enabled: [isEventEnabled] is false for it.
     */
    fun isEventSuspended(eventId: Long): Boolean =
        suspension?.remembered?.contains(eventId) == true

    override fun enableEvent(eventId: Long) {
        suspension?.let { active ->
            if (eventId in active.scope) {
                active.remembered.add(eventId)
                return
            }
        }

        screenEventList.enableEvent(eventId)
        triggerEventList.enableEvent(eventId)
    }

    override fun disableEvent(eventId: Long) {
        suspension?.let { active ->
            if (eventId in active.scope) {
                active.remembered.remove(eventId)
                return
            }
        }

        screenEventList.disableEvent(eventId)
        triggerEventList.disableEvent(eventId)
    }

    override fun toggleEvent(eventId: Long) {
        suspension?.let { active ->
            if (eventId in active.scope) {
                if (!active.remembered.remove(eventId)) active.remembered.add(eventId)
                return
            }
        }

        screenEventList.toggleEvent(eventId)
        triggerEventList.toggleEvent(eventId)
    }

    override fun enableAll() {
        allEventIds().forEach(::enableEvent)
    }

    override fun disableAll() {
        allEventIds().forEach(::disableEvent)
    }

    override fun toggleAll() {
        allEventIds().forEach(::toggleEvent)
    }

    override fun enableAll(scenarioId: Long) {
        scenarioEventIds(scenarioId).forEach(::enableEvent)
    }

    override fun disableAll(scenarioId: Long) {
        scenarioEventIds(scenarioId).forEach(::disableEvent)
    }

    override fun toggleAll(scenarioId: Long) {
        scenarioEventIds(scenarioId).forEach(::toggleEvent)
    }

    override fun suspendAllExcept(keepIds: Set<Long>) {
        if (suspension != null) {
            Log.w(TAG, "suspendAllExcept: a suspension is already active, ignoring")
            return
        }

        val scope = allEventIds().filterNot { it in keepIds }
        val remembered = scope.filter(::isEventEnabled).toMutableSet()

        // Disable while not suspended yet, so the listener sees the real state changes
        scope.forEach { eventId ->
            screenEventList.disableEvent(eventId)
            triggerEventList.disableEvent(eventId)
        }
        suspension = Suspension(scope.toSet(), remembered)
    }

    override fun restoreSuspended() {
        val active = suspension ?: return
        suspension = null

        allEventIds()
            .filter { it in active.remembered }
            .forEach(::enableEvent)
    }

    /** All event ids, screen events first, in their list order. */
    private fun allEventIds(): List<Long> =
        screenEventList.getEventIds() + triggerEventList.getEventIds()

    private fun scenarioEventIds(scenarioId: Long): List<Long> =
        screenEventList.getEventIds(scenarioId) + triggerEventList.getEventIds(scenarioId)
}

private const val TAG = "EventsState"

private class EventList<T : Event>(events: List<T>) {

    /** Set of enabled events ids. */
    private val enabledEventsMap: MutableMap<Long, T> = mutableMapOf()
    /** Map of the all events. */
    private val eventsMap: Map<Long, T> = buildMap {
        events.forEach { event ->
            if (event.enabledOnStart) enabledEventsMap[event.getValidId()] = event
            put(event.getValidId(), event)
        }
    }

    var eventEnabledListener: EventStateListener? = null

    fun isEventEnabled(eventDbId: Long): Boolean =
        enabledEventsMap.containsKey(eventDbId)

    fun areAllEventsDisabled(): Boolean =
        enabledEventsMap.isEmpty()

    fun getEvents(): Collection<T> =
        eventsMap.values

    fun getEventIds(): List<Long> =
        eventsMap.keys.toList()

    fun getEventIds(scenarioId: Long): List<Long> =
        eventsMap.values.filter { it.scenarioId.databaseId == scenarioId }.map { it.getValidId() }

    fun enableEvent(eventId: Long) {
        if (enabledEventsMap.containsKey(eventId)) return
        val event = eventsMap[eventId] ?: return

        enabledEventsMap[eventId] = event
        eventEnabledListener?.onEventEnabled(event)
    }

    fun disableEvent(eventId: Long) {
        if (!enabledEventsMap.containsKey(eventId)) return
        val event = eventsMap[eventId] ?: return

        enabledEventsMap.remove(eventId)
        eventEnabledListener?.onEventDisabled(event)
    }

    fun toggleEvent(eventId: Long) {
        if (enabledEventsMap.containsKey(eventId)) disableEvent(eventId)
        else enableEvent(eventId)
    }
}
