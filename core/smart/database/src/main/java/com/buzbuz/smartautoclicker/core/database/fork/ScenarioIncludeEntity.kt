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

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

const val SCENARIO_INCLUDE_TABLE = "scenario_include"

/** A scenario (module) included by a host scenario. No foreign keys: the scenarios live in another database. */
@Entity(
    tableName = SCENARIO_INCLUDE_TABLE,
    indices = [Index("host_scenario_id"), Index("module_scenario_id")],
)
data class ScenarioIncludeEntity(
    @PrimaryKey(autoGenerate = true) @ColumnInfo(name = "id") val id: Long = 0,
    @ColumnInfo(name = "host_scenario_id") val hostScenarioId: Long,
    @ColumnInfo(name = "module_scenario_id") val moduleScenarioId: Long?,
    @ColumnInfo(name = "module_name") val moduleName: String,
    @ColumnInfo(name = "position") val position: Int,
    @ColumnInfo(name = "call_counter") val callCounter: String? = null,
    @ColumnInfo(name = "pause_host", defaultValue = "1") val pauseHost: Boolean = true,
    @ColumnInfo(name = "load_when_counter") val loadWhenCounter: String? = null,
    @ColumnInfo(name = "load_when_value") val loadWhenValue: Double? = null,
)
