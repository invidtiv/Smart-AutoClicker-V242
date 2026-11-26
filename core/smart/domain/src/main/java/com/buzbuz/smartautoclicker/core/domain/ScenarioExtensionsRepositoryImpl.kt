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

import com.buzbuz.smartautoclicker.core.database.fork.ForkExtensionsDao
import com.buzbuz.smartautoclicker.core.database.fork.ScenarioIncludeEntity
import com.buzbuz.smartautoclicker.core.domain.data.ScenarioDataSource
import com.buzbuz.smartautoclicker.core.domain.model.extensions.MenuItem
import com.buzbuz.smartautoclicker.core.domain.model.extensions.ScenarioInclude
import com.buzbuz.smartautoclicker.core.domain.model.extensions.toDomain
import com.buzbuz.smartautoclicker.core.domain.model.extensions.toEntity

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

import javax.inject.Inject

internal class ScenarioExtensionsRepositoryImpl @Inject constructor(
    private val dao: ForkExtensionsDao,
    private val scenarioDataSource: ScenarioDataSource,
) : ScenarioExtensionsRepository {

    override suspend fun getIncludes(hostScenarioId: Long): List<ScenarioInclude> =
        dao.getIncludes(hostScenarioId).map { it.resolve() }

    override fun getIncludesFlow(hostScenarioId: Long): Flow<List<ScenarioInclude>> =
        dao.getIncludesFlow(hostScenarioId).map { list -> list.map { it.resolve() } }

    override suspend fun setIncludes(hostScenarioId: Long, includes: List<ScenarioInclude>) {
        dao.replaceIncludes(hostScenarioId, includes.mapIndexed { index, include -> include.toEntity(hostScenarioId, index) })
    }

    override suspend fun getMenuItems(scenarioId: Long): List<MenuItem> =
        dao.getMenuItems(scenarioId).map { it.toDomain() }

    override fun getMenuItemsFlow(scenarioId: Long): Flow<List<MenuItem>> =
        dao.getMenuItemsFlow(scenarioId).map { list -> list.map { it.toDomain() } }

    override suspend fun setMenuItems(scenarioId: Long, items: List<MenuItem>) {
        dao.replaceMenuItems(scenarioId, items.mapIndexed { index, item -> item.toEntity(scenarioId, index) })
    }

    override suspend fun rememberAnswers(scenarioId: Long, values: Map<String, Double>) {
        values.forEach { (counterName, value) -> dao.setLastValue(scenarioId, counterName, value) }
    }

    override suspend fun onScenarioDeleted(scenarioId: Long, scenarioName: String?) {
        dao.deleteIncludesOfHost(scenarioId)
        dao.deleteMenuItems(scenarioId)
        if (scenarioName != null) dao.renameModule(scenarioId, scenarioName)
        dao.unlinkModule(scenarioId)
    }

    override suspend fun onScenarioCopied(sourceScenarioId: Long, newScenarioId: Long) {
        val includes = dao.getIncludes(sourceScenarioId)
        if (includes.isNotEmpty()) {
            dao.replaceIncludes(newScenarioId, includes.map { it.copy(id = 0, hostScenarioId = newScenarioId) })
        }

        val items = dao.getMenuItems(sourceScenarioId)
        if (items.isNotEmpty()) {
            dao.replaceMenuItems(newScenarioId, items.map { it.copy(scenarioId = newScenarioId, lastValue = null) })
        }
    }

    override suspend fun linkPendingIncludes(moduleName: String, moduleScenarioId: Long) {
        dao.linkPendingIncludes(moduleName, moduleScenarioId)
    }

    /** A resolved include shows the current name of its module. */
    private suspend fun ScenarioIncludeEntity.resolve(): ScenarioInclude {
        val currentName = moduleScenarioId?.let { scenarioDataSource.getScenario(it)?.scenario?.name }
        return toDomain(moduleName = currentName ?: moduleName)
    }
}
