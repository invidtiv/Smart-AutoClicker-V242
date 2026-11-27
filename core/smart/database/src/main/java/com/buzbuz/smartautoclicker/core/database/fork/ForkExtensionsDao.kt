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
package com.buzbuz.smartautoclicker.core.database.fork

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Transaction
import kotlinx.coroutines.flow.Flow

/** Access to the fork extensions: scenario includes and launch menu items. */
@Dao
interface ForkExtensionsDao {

    @Query("SELECT * FROM $SCENARIO_INCLUDE_TABLE WHERE host_scenario_id = :hostId ORDER BY position")
    suspend fun getIncludes(hostId: Long): List<ScenarioIncludeEntity>

    @Query("SELECT * FROM $SCENARIO_INCLUDE_TABLE WHERE host_scenario_id = :hostId ORDER BY position")
    fun getIncludesFlow(hostId: Long): Flow<List<ScenarioIncludeEntity>>

    @Insert
    suspend fun insertIncludes(includes: List<ScenarioIncludeEntity>)

    @Query("DELETE FROM $SCENARIO_INCLUDE_TABLE WHERE host_scenario_id = :hostId")
    suspend fun deleteIncludesOfHost(hostId: Long)

    @Transaction
    suspend fun replaceIncludes(hostId: Long, includes: List<ScenarioIncludeEntity>) {
        deleteIncludesOfHost(hostId)
        insertIncludes(includes)
    }

    @Query("UPDATE $SCENARIO_INCLUDE_TABLE SET module_name = :moduleName WHERE module_scenario_id = :moduleId")
    suspend fun renameModule(moduleId: Long, moduleName: String)

    @Query("UPDATE $SCENARIO_INCLUDE_TABLE SET module_scenario_id = NULL WHERE module_scenario_id = :moduleId")
    suspend fun unlinkModule(moduleId: Long)

    @Query(
        "UPDATE $SCENARIO_INCLUDE_TABLE SET module_scenario_id = :moduleId " +
            "WHERE module_scenario_id IS NULL AND module_name = :moduleName"
    )
    suspend fun linkPendingIncludes(moduleName: String, moduleId: Long)

    @Query("SELECT * FROM $SCENARIO_MENU_ITEM_TABLE WHERE scenario_id = :scenarioId ORDER BY position")
    suspend fun getMenuItems(scenarioId: Long): List<ScenarioMenuItemEntity>

    @Query("SELECT * FROM $SCENARIO_MENU_ITEM_TABLE WHERE scenario_id = :scenarioId ORDER BY position")
    fun getMenuItemsFlow(scenarioId: Long): Flow<List<ScenarioMenuItemEntity>>

    @Insert
    suspend fun insertMenuItems(items: List<ScenarioMenuItemEntity>)

    @Query("DELETE FROM $SCENARIO_MENU_ITEM_TABLE WHERE scenario_id = :scenarioId")
    suspend fun deleteMenuItems(scenarioId: Long)

    @Transaction
    suspend fun replaceMenuItems(scenarioId: Long, items: List<ScenarioMenuItemEntity>) {
        deleteMenuItems(scenarioId)
        insertMenuItems(items)
    }

    @Query(
        "UPDATE $SCENARIO_MENU_ITEM_TABLE SET last_value = :value " +
            "WHERE scenario_id = :scenarioId AND counter_name = :counterName"
    )
    suspend fun setLastValue(scenarioId: Long, counterName: String, value: Double)
}
