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
package com.buzbuz.smartautoclicker.core.domain

import com.buzbuz.smartautoclicker.core.domain.model.extensions.MenuItem
import com.buzbuz.smartautoclicker.core.domain.model.extensions.ScenarioInclude

import kotlinx.coroutines.flow.Flow

/** Access to the scenario includes (modules) and launch menu items. */
interface ScenarioExtensionsRepository {

    /** Includes of a host, ordered by position. */
    suspend fun getIncludes(hostScenarioId: Long): List<ScenarioInclude>
    fun getIncludesFlow(hostScenarioId: Long): Flow<List<ScenarioInclude>>
    /** Replaces all the includes of the host. */
    suspend fun setIncludes(hostScenarioId: Long, includes: List<ScenarioInclude>)

    /** Menu items of a scenario, ordered by position. */
    suspend fun getMenuItems(scenarioId: Long): List<MenuItem>
    fun getMenuItemsFlow(scenarioId: Long): Flow<List<MenuItem>>
    /** Replaces all the menu items of the scenario. */
    suspend fun setMenuItems(scenarioId: Long, items: List<MenuItem>)

    /** Sets the last value of the menu items bound to the given counters. */
    suspend fun rememberAnswers(scenarioId: Long, values: Map<String, Double>)

    /** [scenarioName] is the current name of the deleted scenario, used to refresh the includes that point at it. */
    suspend fun onScenarioDeleted(scenarioId: Long, scenarioName: String?)
    suspend fun onScenarioCopied(sourceScenarioId: Long, newScenarioId: Long)
    suspend fun linkPendingIncludes(moduleName: String, moduleScenarioId: Long)
}
