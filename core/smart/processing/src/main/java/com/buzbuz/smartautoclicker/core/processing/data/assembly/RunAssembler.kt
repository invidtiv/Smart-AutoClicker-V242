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

import javax.inject.Inject

/** Reads a scenario from the repository and applies option values as counter start values. */
internal class RunAssembler @Inject constructor(
    private val scenarioRepository: IRepository,
) {

    /**
     * Assemble the data required to run a scenario.
     *
     * @param scenarioId the identifier of the scenario.
     * @param optionValues counter name to start value. Unknown names and non finite values are ignored.
     * @return the assembled run, or null if the scenario does not exist.
     */
    suspend fun assemble(scenarioId: Long, optionValues: Map<String, Double> = emptyMap()): AssembledRun? {
        val scenario = scenarioRepository.getScenario(scenarioId) ?: return null
        val counters = scenarioRepository.getCounters(scenarioId)

        val knownNames = counters.map { it.counterName }.toSet()
        val validOverrides = optionValues.filter { (name, value) ->
            when {
                name !in knownNames -> {
                    Log.w(TAG, "Ignoring option for unknown counter '$name'")
                    false
                }
                !value.isFinite() -> {
                    Log.w(TAG, "Ignoring non finite value for counter '$name': $value")
                    false
                }
                else -> true
            }
        }

        return AssembledRun(
            scenario = scenario,
            screenEvents = scenarioRepository.getScreenEvents(scenarioId),
            triggerEvents = scenarioRepository.getTriggerEvents(scenarioId),
            counters = counters.map { counter ->
                validOverrides[counter.counterName]?.let { counter.copy(defaultValue = it) } ?: counter
            },
        )
    }
}

private const val TAG = "RunAssembler"
