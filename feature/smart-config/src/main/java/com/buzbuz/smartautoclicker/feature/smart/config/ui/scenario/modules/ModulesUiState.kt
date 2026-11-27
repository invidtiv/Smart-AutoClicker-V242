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

/**
 * @param isAvailable false when the host has never been saved: it can't have modules yet.
 * @param items the modules included in the host, in order.
 * @param candidates the scenarios that can be added as a module (not the host, not already included).
 */
data class ModulesUiState(
    val isAvailable: Boolean,
    val items: List<ModuleUiItem>,
    val candidates: List<ModuleCandidate>,
)

/**
 * A module included in the host.
 *
 * @param position the index of the module in the host list.
 * @param isMissing true when the module scenario can't be found: it can only be removed.
 */
data class ModuleUiItem(
    val position: Int,
    val moduleScenarioId: Long?,
    val name: String,
    val isMissing: Boolean,
    val isConfigurable: Boolean,
    val callCounter: String?,
    val pauseHost: Boolean,
    val loadWhenCounter: String?,
    val loadWhenValue: Double?,
    val canMoveUp: Boolean,
    val canMoveDown: Boolean,
)

/** A scenario that can be added as a module. */
data class ModuleCandidate(
    val scenarioId: Long,
    val name: String,
)

/**
 * The module settings being edited in the [ModuleConfigDialog].
 *
 * @param isConfigurable false when the module can't be found in the host includes: nothing can be edited.
 * @param callCounterNames the counters of the module that can call it. "None" is not part of it.
 * @param isPauseHostEnabled true when a call counter is selected: pausing the host only applies to a called module.
 * @param loadWhenCounterNames the saved counters of the host that can be used as a load condition.
 * @param loadWhenValueError true when a "load when" counter is selected without a valid number.
 */
data class ModuleConfigUiState(
    val moduleName: String,
    val isConfigurable: Boolean,
    val callCounterNames: List<String>,
    val callCounter: String?,
    val isPauseHostEnabled: Boolean,
    val pauseHost: Boolean,
    val loadWhenCounterNames: List<String>,
    val loadWhenCounter: String?,
    val loadWhenValueText: String,
    val loadWhenValueError: Boolean,
    val canBeSaved: Boolean,
)
