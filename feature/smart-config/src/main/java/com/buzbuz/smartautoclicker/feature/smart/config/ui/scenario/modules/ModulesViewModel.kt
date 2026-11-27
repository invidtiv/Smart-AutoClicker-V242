/*
 * Copyright (C) 2026 Kevin Buzeau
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
package com.buzbuz.smartautoclicker.feature.smart.config.ui.scenario.modules

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope

import com.buzbuz.smartautoclicker.core.domain.IRepository
import com.buzbuz.smartautoclicker.core.domain.ScenarioExtensionsRepository
import com.buzbuz.smartautoclicker.core.domain.model.extensions.ScenarioInclude
import com.buzbuz.smartautoclicker.core.domain.model.scenario.Scenario
import com.buzbuz.smartautoclicker.feature.smart.config.domain.EditionRepository
import com.buzbuz.smartautoclicker.feature.smart.config.domain.usecase.counter.hostDatabaseId

import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

import javax.inject.Inject

/**
 * View model for the [ModulesDialog]: the list of modules included in the edited scenario (the host).
 *
 * Every change is written to the database right away, independently of the scenario edition. The host must have been
 * saved (valid database id) to have modules.
 */
class ModulesViewModel @Inject constructor(
    editionRepository: EditionRepository,
    private val repository: IRepository,
    private val extensionsRepository: ScenarioExtensionsRepository,
) : ViewModel() {

    /** The database id of the host, null if it has never been saved. */
    private val hostId: Long? = editionRepository.editionState.getScenario().hostDatabaseId()

    /** Changes are read-modify-write of the whole list: they must not interleave. */
    private val writeMutex = Mutex()

    val uiState: StateFlow<ModulesUiState?> = run {
        val id = hostId
        if (id == null) flowOf(ModulesUiState(isAvailable = false, items = emptyList(), candidates = emptyList()))
        else combine(extensionsRepository.getIncludesFlow(id), repository.scenarios) { includes, scenarios ->
            toUiState(id, includes, scenarios)
        }
    }.stateIn(viewModelScope, SharingStarted.Eagerly, null)

    /** Add the scenario as the last module. Ignored for the host itself and for a scenario already included. */
    fun addModule(scenarioId: Long) = editIncludes { hostId, current ->
        if (scenarioId == hostId || current.any { it.moduleScenarioId == scenarioId }) return@editIncludes null
        val module = repository.getScenario(scenarioId) ?: return@editIncludes null

        current + ScenarioInclude(
            hostScenarioId = hostId,
            moduleScenarioId = scenarioId,
            moduleName = module.name,
            position = current.size,
            callCounter = null,
            pauseHost = true,
        )
    }

    /**
     * Remove the module at [position], only if it is still the one the user saw ([moduleScenarioId] and [moduleName]):
     * the list may have changed between the click and the serialized edit.
     */
    fun removeModule(position: Int, moduleScenarioId: Long?, moduleName: String) = editIncludes { _, current ->
        if (!current.isSameAt(position, moduleScenarioId, moduleName)) null
        else current.filterIndexed { index, _ -> index != position }
    }

    fun moveModuleUp(position: Int, moduleScenarioId: Long?, moduleName: String) = editIncludes { _, current ->
        if (!current.isSameAt(position, moduleScenarioId, moduleName)) null else current.moved(position, -1)
    }

    fun moveModuleDown(position: Int, moduleScenarioId: Long?, moduleName: String) = editIncludes { _, current ->
        if (!current.isSameAt(position, moduleScenarioId, moduleName)) null else current.moved(position, 1)
    }

    /**
     * Read the current includes, transform them and write the result with positions following the list order.
     * @param transform returns the new list, or null to change nothing.
     */
    private fun editIncludes(transform: suspend (hostId: Long, current: List<ScenarioInclude>) -> List<ScenarioInclude>?) {
        val id = hostId ?: return
        viewModelScope.launch {
            writeMutex.withLock {
                val newIncludes = transform(id, extensionsRepository.getIncludes(id)) ?: return@withLock
                extensionsRepository.setIncludes(
                    id,
                    newIncludes.mapIndexed { index, include -> include.copy(position = index) },
                )
            }
        }
    }
}

private fun toUiState(hostId: Long, includes: List<ScenarioInclude>, scenarios: List<Scenario>): ModulesUiState {
    val existingIds = scenarios.mapTo(mutableSetOf()) { it.id.databaseId }
    val includedIds = includes.mapNotNullTo(mutableSetOf()) { it.moduleScenarioId }

    return ModulesUiState(
        isAvailable = true,
        items = includes.mapIndexed { index, include ->
            val isMissing = include.moduleScenarioId == null || include.moduleScenarioId !in existingIds
            ModuleUiItem(
                position = index,
                moduleScenarioId = include.moduleScenarioId,
                name = include.moduleName,
                isMissing = isMissing,
                isConfigurable = !isMissing,
                callCounter = include.callCounter,
                pauseHost = include.pauseHost,
                loadWhenCounter = include.loadWhenCounter,
                loadWhenValue = include.loadWhenValue,
                canMoveUp = index > 0,
                canMoveDown = index < includes.lastIndex,
            )
        },
        candidates = scenarios
            .filter { scenario -> scenario.id.databaseId != hostId && scenario.id.databaseId !in includedIds }
            .sortedBy { scenario -> scenario.name.lowercase() }
            .map { scenario -> ModuleCandidate(scenarioId = scenario.id.databaseId, name = scenario.name) },
    )
}

private fun List<ScenarioInclude>.isSameAt(position: Int, moduleScenarioId: Long?, moduleName: String): Boolean =
    getOrNull(position)?.let { it.moduleScenarioId == moduleScenarioId && it.moduleName == moduleName } == true

private fun List<ScenarioInclude>.moved(position: Int, offset: Int): List<ScenarioInclude>? {
    val to = position + offset
    if (position !in indices || to !in indices) return null

    return toMutableList().apply { add(to, removeAt(position)) }
}
