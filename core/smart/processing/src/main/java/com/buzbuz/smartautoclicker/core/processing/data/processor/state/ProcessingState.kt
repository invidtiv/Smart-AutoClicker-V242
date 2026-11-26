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

import android.content.Context
import android.util.Log

import com.buzbuz.smartautoclicker.core.domain.model.condition.TriggerCondition
import com.buzbuz.smartautoclicker.core.domain.model.counter.Counter
import com.buzbuz.smartautoclicker.core.domain.model.event.Event
import com.buzbuz.smartautoclicker.core.domain.model.event.ScreenEvent
import com.buzbuz.smartautoclicker.core.domain.model.event.TriggerEvent
import com.buzbuz.smartautoclicker.core.processing.data.assembly.LoadedModule
import com.buzbuz.smartautoclicker.core.processing.domain.SmartProcessingListener

/**
 * The state of a processing run.
 *
 * With [modules], a module with a call counter is called when its counter goes from zero to non-zero: its entry
 * events are enabled and, if it pauses the host, every other event is suspended first. It returns when its counter
 * goes back to zero: all its events are disabled and the suspended events are restored. A called module left with no
 * enabled event returns by itself (its counter is set to 0), so that the host takes over instead of the run stopping.
 */
internal class ProcessingState(
    screenEvents: List<ScreenEvent>,
    triggerEvents: List<TriggerEvent>,
    counters: List<Counter>,
    private val progressListener: SmartProcessingListener?,
    modules: List<LoadedModule> = emptyList(),
    private val eventsState: EventsState = EventsState(screenEvents, triggerEvents),
    private val broadcastsState: BroadcastsState = BroadcastsState(triggerEvents),
    private val countersState: CountersState = CountersState(counters, progressListener),
    private val timersState: TimersState = TimersState(triggerEvents),
    private val cooldownState: CooldownsState = CooldownsState(),
) : IBroadcastsState by broadcastsState, ICountersState by countersState, ITimersState by timersState,
    IEventsState by eventsState, ICooldownsState by cooldownState {

    /** The modules that can be called, those with a call counter. */
    private val callableModules: List<LoadedModule> = modules.filter { it.callCounter != null }
    /** The modules currently called. */
    private val activeCalls: MutableSet<LoadedModule> = linkedSetOf()
    /** The called module holding the host pause, if any. */
    private var pauseHolder: LoadedModule? = null

    /** Depth of the operations during which the auto-return check is deferred to their end. */
    private var autoReturnDeferDepth: Int = 0
    /** True when an auto-return check has been requested but not run yet. */
    private var autoReturnPending: Boolean = false
    /** True while the auto-return check is running, to avoid reentering it. */
    private var autoReturnRunning: Boolean = false

    init {
        eventsState.setEventStateListener(object : EventStateListener {
            override fun onEventEnabled(event: Event): Unit = this@ProcessingState.onEventEnabled(event)
            override fun onEventDisabled(event: Event): Unit = this@ProcessingState.onEventDisabled(event)
        })
    }

    fun onProcessingStarted(context: Context) {
        broadcastsState.onProcessingStarted(context)
        timersState.onProcessingStarted()

        if (callableModules.isEmpty()) return
        deferAutoReturn {
            callableModules.forEach { module ->
                val value = countersState.getCounterValue(module.callCounter!!) ?: return@forEach
                if (value != 0.0 && module !in activeCalls) callModule(module)
            }
        }
    }

    fun onProcessingStopped() {
        broadcastsState.onProcessingStopped()
        timersState.onProcessingStopped()
    }

    fun clearIterationState() {
        broadcastsState.clearReceivedBroadcast()
    }

    /**
     * Execute several event state changes as one: a called module left with no enabled event in the middle of them
     * does not return until they are all applied.
     */
    fun batchEventChanges(changes: () -> Unit) {
        deferAutoReturn(changes)
    }

    /**
     * Same as [batchEventChanges], for a block that suspends. The deferred check runs when the outermost batch closes,
     * also if the block throws or is cancelled.
     */
    suspend fun <T> batchEventChangesSuspending(block: suspend () -> T): T {
        autoReturnDeferDepth++
        try {
            return block()
        } finally {
            autoReturnDeferDepth--
            if (autoReturnDeferDepth == 0 && autoReturnPending) runAutoReturn()
        }
    }

    override fun setCounterValue(counterName: String, value: Double) {
        if (callableModules.isEmpty()) {
            countersState.setCounterValue(counterName, value)
            return
        }

        val previous = countersState.getCounterValue(counterName)
        countersState.setCounterValue(counterName, value)
        if (previous == null) return // Unknown counter, ignored

        val wasZero = previous == 0.0
        val isZero = value == 0.0
        if (wasZero == isZero) return

        deferAutoReturn {
            callableModules.forEach { module ->
                if (module.callCounter != counterName) return@forEach
                if (wasZero) callModule(module) else returnModule(module)
            }
        }
    }

    override fun enableEvent(eventId: Long): Unit = deferAutoReturn { eventsState.enableEvent(eventId) }
    override fun disableEvent(eventId: Long): Unit = deferAutoReturn { eventsState.disableEvent(eventId) }
    override fun toggleEvent(eventId: Long): Unit = deferAutoReturn { eventsState.toggleEvent(eventId) }
    override fun enableAll(): Unit = deferAutoReturn { eventsState.enableAll() }
    override fun disableAll(): Unit = deferAutoReturn { eventsState.disableAll() }
    override fun toggleAll(): Unit = deferAutoReturn { eventsState.toggleAll() }
    override fun enableAll(scenarioId: Long): Unit = deferAutoReturn { eventsState.enableAll(scenarioId) }
    override fun disableAll(scenarioId: Long): Unit = deferAutoReturn { eventsState.disableAll(scenarioId) }
    override fun toggleAll(scenarioId: Long): Unit = deferAutoReturn { eventsState.toggleAll(scenarioId) }

    private fun callModule(module: LoadedModule) {
        if (module.pauseHost) {
            val holder = pauseHolder
            if (holder != null && holder != module) {
                Log.w(TAG, "Call of module ${module.name} ignored: module ${holder.name} already pauses the host")
                return
            }
            if (holder == null) {
                pauseHolder = module
                eventsState.suspendAllExcept(module.eventIds)
            }
        }

        Log.d(TAG, "Calling module ${module.name}")
        activeCalls.add(module)
        module.entryEventIds.forEach(eventsState::enableEvent)

        // A module with nothing enabled after its call returns at once
        autoReturnPending = true
    }

    private fun returnModule(module: LoadedModule) {
        if (!activeCalls.remove(module)) return

        Log.d(TAG, "Returning from module ${module.name}")
        module.eventIds.forEach(eventsState::disableEvent)

        if (pauseHolder == module) {
            pauseHolder = null
            eventsState.restoreSuspended()
        }

        // Other calls may have been left with nothing enabled while this one held the pause
        if (activeCalls.isNotEmpty()) autoReturnPending = true
    }

    /** A called module is stuck when none of its events is enabled, or will be once the host pause ends. */
    private fun LoadedModule.isStuck(): Boolean =
        eventIds.none { eventsState.isEventEnabled(it) || eventsState.isEventSuspended(it) }

    private fun <T> deferAutoReturn(block: () -> T): T {
        autoReturnDeferDepth++
        try {
            return block()
        } finally {
            autoReturnDeferDepth--
            if (autoReturnDeferDepth == 0 && autoReturnPending) runAutoReturn()
        }
    }

    private fun requestAutoReturn() {
        if (activeCalls.isEmpty()) return
        autoReturnPending = true
        if (autoReturnDeferDepth == 0) runAutoReturn()
    }

    private fun runAutoReturn() {
        if (autoReturnRunning) return
        autoReturnRunning = true

        try {
            autoReturnPending = false
            while (true) {
                val stuck = activeCalls.firstOrNull { it.isStuck() } ?: break

                Log.i(TAG, "Module ${stuck.name} has no enabled event, returning to the host")
                setCounterValue(stuck.callCounter!!, 0.0)
                // Should not happen, the counter going to 0 returns the module. Ensures the loop always ends.
                if (stuck in activeCalls) deferAutoReturn { returnModule(stuck) }
            }
            autoReturnPending = false
        } finally {
            autoReturnRunning = false
        }
    }

    private fun onEventEnabled(event: Event) {
        event.conditions.forEach { condition ->
            if (condition is TriggerCondition.OnTimerReached) timersState.setTimerStartToNow(condition)
        }

        progressListener?.onEventStateChanged(event = event, newValue = true)
    }

    private fun onEventDisabled(event: Event) {
        event.conditions.forEach { condition ->
            if (condition is TriggerCondition.OnTimerReached) timersState.setTimerToDisabled(condition.getValidId())
        }

        cooldownState.removeCooldown(event)
        progressListener?.onEventStateChanged(event = event, newValue = false)

        requestAutoReturn()
    }
}

private const val TAG = "ProcessingState"
