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
package com.buzbuz.smartautoclicker.feature.smart.config.ui.counter.launchoption

import androidx.annotation.StringRes

import com.buzbuz.smartautoclicker.core.domain.model.extensions.MenuItemType
import com.buzbuz.smartautoclicker.core.ui.bindings.dropdown.DropdownItem
import com.buzbuz.smartautoclicker.feature.smart.config.R

data class CounterLaunchOptionUiState(
    val counterName: String,
    /** False when the counter is not in the saved scenario yet: nothing can be edited. */
    val isConfigurable: Boolean,
    val isEnabled: Boolean,
    val label: String,
    val typeItem: MenuTypeDropdownItem,
    val options: List<LaunchOptionChoiceUi>,
    val minText: String,
    val maxText: String,
    val minError: Boolean,
    val maxError: Boolean,
    /** True when both bounds are set and min is greater than max. */
    val rangeError: Boolean,
    /** True when the type is CHOICE and there is no option. */
    val noOptionError: Boolean,
    val canBeSaved: Boolean,
)

data class LaunchOptionChoiceUi(
    val id: Long,
    val label: String,
    val valueText: String,
    val labelError: Boolean,
    val valueError: Boolean,
    val canMoveUp: Boolean,
    val canMoveDown: Boolean,
)

sealed class MenuTypeDropdownItem(
    @StringRes title: Int,
    @StringRes helperText: Int,
    val type: MenuItemType,
) : DropdownItem(title, helperText) {

    data object Switch : MenuTypeDropdownItem(
        R.string.dropdown_item_launch_option_type_switch,
        R.string.dropdown_helper_text_launch_option_type_switch,
        MenuItemType.SWITCH,
    )
    data object Choice : MenuTypeDropdownItem(
        R.string.dropdown_item_launch_option_type_choice,
        R.string.dropdown_helper_text_launch_option_type_choice,
        MenuItemType.CHOICE,
    )
    data object Number : MenuTypeDropdownItem(
        R.string.dropdown_item_launch_option_type_number,
        R.string.dropdown_helper_text_launch_option_type_number,
        MenuItemType.NUMBER,
    )
}

val menuTypeDropdownItems: List<MenuTypeDropdownItem>
    get() = listOf(MenuTypeDropdownItem.Switch, MenuTypeDropdownItem.Choice, MenuTypeDropdownItem.Number)

fun MenuItemType.toDropdownItem(): MenuTypeDropdownItem =
    when (this) {
        MenuItemType.SWITCH -> MenuTypeDropdownItem.Switch
        MenuItemType.CHOICE -> MenuTypeDropdownItem.Choice
        MenuItemType.NUMBER -> MenuTypeDropdownItem.Number
    }
