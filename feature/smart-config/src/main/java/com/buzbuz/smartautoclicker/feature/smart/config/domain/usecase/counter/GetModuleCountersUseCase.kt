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
package com.buzbuz.smartautoclicker.feature.smart.config.domain.usecase.counter

import com.buzbuz.smartautoclicker.core.domain.IRepository
import com.buzbuz.smartautoclicker.core.domain.ScenarioExtensionsRepository
import com.buzbuz.smartautoclicker.core.domain.model.counter.Counter
import com.buzbuz.smartautoclicker.core.domain.model.scenario.Scenario
import com.buzbuz.smartautoclicker.feature.smart.config.domain.EditionRepository

import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map

import javax.inject.Inject

/** A counter declared by a module included in the edited scenario. */
data class ModuleCounter(
    val counter: Counter,
    val moduleName: String,
)

/** A counter that can be selected in the edited scenario: one of its own, or one of a module ([moduleName] set). */
data class SelectableCounter(
    val counter: Counter,
    val moduleName: String? = null,
)

/**
 * Get the counters declared by the resolved modules included in the edited scenario, in include order.
 *
 * Unresolved includes contribute nothing. The scenario must be saved (valid database id) to have includes.
 */
class GetModuleCountersUseCase @Inject constructor(
    private val editionRepository: EditionRepository,
    private val repository: IRepository,
    private val extensionsRepository: ScenarioExtensionsRepository,
) {

    @OptIn(ExperimentalCoroutinesApi::class)
    operator fun invoke(): Flow<List<ModuleCounter>> =
        editionRepository.editionState.scenarioState
            .map { it.value.hostDatabaseId() }
            .distinctUntilChanged()
            .flatMapLatest { hostId ->
                if (hostId == null) flowOf(emptyList())
                else extensionsRepository.getIncludesFlow(hostId).flatMapLatest { includes ->
                    val resolved = includes.filter { it.moduleScenarioId != null && it.moduleScenarioId != hostId }
                    if (resolved.isEmpty()) flowOf(emptyList())
                    else combine(
                        resolved.map { include ->
                            repository.getCountersFlow(include.moduleScenarioId!!).map { counters ->
                                counters.map { counter -> ModuleCounter(counter, include.moduleName) }
                            }
                        }
                    ) { countersPerModule -> countersPerModule.flatMap { it } }
                }
            }
}

/**
 * Merge the counters of the edited scenario with the ones of its modules.
 *
 * The scenario counters come first, sorted by name, then the module counters, sorted by name. A module counter with the
 * same name as a scenario counter is not listed (the scenario one wins), and a name declared by several modules is only
 * listed once, for the first module declaring it.
 */
fun selectableCounters(hostCounters: List<Counter>, moduleCounters: List<ModuleCounter>): List<SelectableCounter> {
    val names = hostCounters.mapTo(mutableSetOf()) { it.counterName }
    val fromModules = moduleCounters.filter { names.add(it.counter.counterName) }

    return hostCounters.sortedBy { it.counterName }.map { SelectableCounter(it) } +
            fromModules.sortedBy { it.counter.counterName }.map { SelectableCounter(it.counter, it.moduleName) }
}

/** Find the counter with this name, in the edited scenario first, then in its modules. Null if none declares it. */
fun findSelectableCounter(
    name: String,
    hostCounter: Counter?,
    moduleCounters: List<ModuleCounter>,
): SelectableCounter? =
    hostCounter?.let { SelectableCounter(it) }
        ?: moduleCounters.find { it.counter.counterName == name }?.let { SelectableCounter(it.counter, it.moduleName) }

/** The database id of this scenario if it has been saved, null if it has never been. */
fun Scenario?.hostDatabaseId(): Long? =
    this?.id?.takeIf { it.isInDatabase() }?.databaseId
