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

const val SCENARIO_MENU_ITEM_TABLE = "scenario_menu_item"

/** A launch menu item of a scenario, bound to one of its counters. [type] and [options] are encoded by the domain. */
@Entity(
    tableName = SCENARIO_MENU_ITEM_TABLE,
    primaryKeys = ["scenario_id", "counter_name"],
)
data class ScenarioMenuItemEntity(
    @ColumnInfo(name = "scenario_id") val scenarioId: Long,
    @ColumnInfo(name = "counter_name") val counterName: String,
    @ColumnInfo(name = "position") val position: Int,
    @ColumnInfo(name = "label") val label: String,
    @ColumnInfo(name = "type") val type: String,
    @ColumnInfo(name = "options") val options: String? = null,
    @ColumnInfo(name = "last_value") val lastValue: Double? = null,
)
