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
package com.buzbuz.smartautoclicker.core.domain.model.extensions

/** A scenario (module) included by a host scenario. [moduleScenarioId] is null while the module is unresolved. */
data class ScenarioInclude(
    val id: Long = 0,
    val hostScenarioId: Long,
    val moduleScenarioId: Long?,
    val moduleName: String,
    val position: Int,
    val callCounter: String? = null,
    val pauseHost: Boolean = true,
    val loadWhenCounter: String? = null,
    val loadWhenValue: Double? = null,
)

/** Type of input of a launch menu item. */
enum class MenuItemType { SWITCH, CHOICE, NUMBER }

/** One selectable value of a [MenuItemType.CHOICE] item. */
data class MenuOption(val label: String, val value: Double)

/** A launch menu item of a scenario, bound to one of its counters. */
data class MenuItem(
    val scenarioId: Long,
    val counterName: String,
    val position: Int,
    val label: String,
    val type: MenuItemType,
    val options: List<MenuOption> = emptyList(),
    val min: Double? = null,
    val max: Double? = null,
    val lastValue: Double? = null,
)
