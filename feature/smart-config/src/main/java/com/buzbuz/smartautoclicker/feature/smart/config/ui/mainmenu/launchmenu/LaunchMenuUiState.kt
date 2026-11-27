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
package com.buzbuz.smartautoclicker.feature.smart.config.ui.mainmenu.launchmenu

data class LaunchMenuUiState(
    val scenarioName: String,
    val items: List<LaunchMenuItemUi>,
    val canStart: Boolean,
)

sealed class LaunchMenuItemUi {

    abstract val counterName: String
    abstract val label: String

    data class Switch(
        override val counterName: String,
        override val label: String,
        val isChecked: Boolean,
    ) : LaunchMenuItemUi()

    data class Choice(
        override val counterName: String,
        override val label: String,
        val optionLabels: List<String>,
        val selectedIndex: Int,
    ) : LaunchMenuItemUi()

    data class Number(
        override val counterName: String,
        override val label: String,
        val text: String,
        val minText: String?,
        val maxText: String?,
        val error: NumberError?,
    ) : LaunchMenuItemUi()
}

enum class NumberError {
    /** The field is empty. */
    EMPTY,
    /** The text is not a finite number. */
    INVALID,
    /** The number is outside of the min/max range of the item. */
    OUT_OF_RANGE,
}
