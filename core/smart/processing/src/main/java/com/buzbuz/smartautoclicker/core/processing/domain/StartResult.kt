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
package com.buzbuz.smartautoclicker.core.processing.domain

/** Outcome of [SmartProcessingRepository.startDetection]. */
sealed interface StartResult {
    /** The detection was started. */
    data object Started : StartResult
    /** The scenario to start does not exist (or none is set). */
    data object ScenarioNotFound : StartResult
    /** Some included modules are required but missing; nothing was started. */
    data class MissingModules(val names: List<String>) : StartResult
}
