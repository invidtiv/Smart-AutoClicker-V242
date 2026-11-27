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
package com.buzbuz.smartautoclicker.core.processing.data.assembly

import android.util.Log

import com.buzbuz.smartautoclicker.core.domain.IRepository
import com.buzbuz.smartautoclicker.core.domain.ScenarioExtensionsRepository
import com.buzbuz.smartautoclicker.core.domain.model.counter.Counter
import com.buzbuz.smartautoclicker.core.domain.model.event.ScreenEvent
import com.buzbuz.smartautoclicker.core.domain.model.event.TriggerEvent

import javax.inject.Inject
import kotlinx.coroutines.CancellationException

/**
 * Reads a scenario and its included modules from the repositories, and resolves counter start values.
 *
 * Start value precedence per counter: option value, else menu last value, else default value.
 */
internal class RunAssembler @Inject constructor(
    private val scenarioRepository: IRepository,
    private val extensionsRepository: ScenarioExtensionsRepository,
) {

    /**
     * Assemble the data required to run a scenario.
     *
     * @param scenarioId the identifier of the scenario.
     * @param optionValues counter name to start value. Unknown names and non finite values are ignored.
     */
    suspend fun assemble(scenarioId: Long, optionValues: Map<String, Double> = emptyMap()): AssemblyResult {
        val scenario = scenarioRepository.getScenario(scenarioId) ?: return AssemblyResult.ScenarioNotFound

        val validOptions = optionValues.filter { (name, value) ->
            if (!value.isFinite()) Log.w(TAG, "Ignoring non finite value for counter '$name': $value")
            value.isFinite()
        }

        // Host counters with resolved start values
        val menuItems = try {
            extensionsRepository.getMenuItems(scenarioId)
        } catch (ce: CancellationException) {
            throw ce
        } catch (e: Exception) {
            Log.e(TAG, "Can't read the launch menu of scenario $scenarioId, using defaults", e)
            emptyList()
        }
        val lastValues = menuItems
            .mapNotNull { item -> item.lastValue?.takeIf { it.isFinite() }?.let { item.counterName to it } }
            .toMap()
        val hostCounters = scenarioRepository.getCounters(scenarioId).map { counter ->
            val start = validOptions[counter.counterName] ?: lastValues[counter.counterName]
            if (start != null) counter.copy(defaultValue = start) else counter
        }
        val hostStartValues = hostCounters.associate { it.counterName to it.defaultValue }

        // Modules
        val hostScreenEvents = scenarioRepository.getScreenEvents(scenarioId)
        val screenEvents = hostScreenEvents.toMutableList()
        val triggerEvents = scenarioRepository.getTriggerEvents(scenarioId).toMutableList()
        val counters = hostCounters.toMutableList()
        val modules = mutableListOf<LoadedModule>()
        val missing = mutableListOf<String>()
        val loadedIds = mutableSetOf<Long>()
        // Computed only once a module event needs it
        var lastPriority: Int? = null

        val includes = try {
            extensionsRepository.getIncludes(scenarioId)
        } catch (ce: CancellationException) {
            throw ce
        } catch (e: Exception) {
            Log.e(TAG, "Can't read the includes of scenario $scenarioId, starting the host alone", e)
            emptyList()
        }

        for (include in includes) {
            val moduleId = include.moduleScenarioId
            if (moduleId == scenarioId) continue
            if (moduleId != null && moduleId in loadedIds) continue
            if (include.loadWhenCounter != null && hostStartValues[include.loadWhenCounter] != include.loadWhenValue)
                continue

            val moduleScenario = moduleId?.let { scenarioRepository.getScenario(it) }
            if (moduleId == null || moduleScenario == null) {
                if (include.moduleName !in missing) missing += include.moduleName
                continue
            }
            loadedIds += moduleId

            val hasCall = include.callCounter != null
            val moduleScreen = scenarioRepository.getScreenEvents(moduleId)
            val moduleTrigger = scenarioRepository.getTriggerEvents(moduleId)

            val entryIds = if (hasCall) {
                (moduleScreen.filter { it.enabledOnStart }.map { it.id.databaseId } +
                        moduleTrigger.filter { it.enabledOnStart }.map { it.id.databaseId }).toSet()
            } else emptySet()

            for (event in moduleScreen) {
                val priority = (lastPriority ?: (hostScreenEvents.maxOfOrNull { it.priority } ?: -1)) + 1
                lastPriority = priority
                screenEvents += event.withPriority(priority, hasCall)
            }
            for (event in moduleTrigger) {
                triggerEvents += if (hasCall) event.copy(enabledOnStart = false) else event
            }
            for (counter in scenarioRepository.getCounters(moduleId)) {
                if (counters.none { it.counterName == counter.counterName }) {
                    counters += counter.withOption(validOptions)
                }
            }

            modules += LoadedModule(
                scenarioId = moduleId,
                name = moduleScenario.name,
                callCounter = include.callCounter,
                pauseHost = include.pauseHost,
                eventIds = (moduleScreen.map { it.id.databaseId } + moduleTrigger.map { it.id.databaseId }).toSet(),
                entryEventIds = entryIds,
            )
        }

        if (missing.isNotEmpty()) return AssemblyResult.MissingModules(missing)

        val knownNames = counters.map { it.counterName }.toSet()
        validOptions.keys.filter { it !in knownNames }
            .forEach { Log.w(TAG, "Ignoring option for unknown counter '$it'") }

        return AssemblyResult.Success(
            AssembledRun(
                scenario = scenario,
                screenEvents = screenEvents,
                triggerEvents = triggerEvents,
                counters = counters,
                modules = modules,
            )
        )
    }

    private fun ScreenEvent.withPriority(newPriority: Int, disable: Boolean): ScreenEvent =
        copy(priority = newPriority, enabledOnStart = if (disable) false else enabledOnStart)

    private fun Counter.withOption(options: Map<String, Double>): Counter =
        options[counterName]?.let { copy(defaultValue = it) } ?: this
}

private const val TAG = "RunAssembler"
