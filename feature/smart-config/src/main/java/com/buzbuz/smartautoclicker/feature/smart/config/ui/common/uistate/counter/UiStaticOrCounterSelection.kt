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
package com.buzbuz.smartautoclicker.feature.smart.config.ui.common.uistate.counter

import android.content.Context

import com.buzbuz.smartautoclicker.core.domain.model.condition.ScreenCondition
import com.buzbuz.smartautoclicker.core.domain.model.counter.Counter
import com.buzbuz.smartautoclicker.feature.smart.config.domain.usecase.counter.SelectableCounter
import com.buzbuz.smartautoclicker.feature.smart.config.ui.common.formatters.getConditionOperandDisplayString
import com.buzbuz.smartautoclicker.feature.smart.config.ui.common.formatters.toNaturalDisplayString

sealed class UiStaticOrCounterSelection {
    data class StaticValue(val value: Double): UiStaticOrCounterSelection()
    /**
     * @param counter the selected counter, null if none is selected or the name is unknown.
     * @param moduleName the name of the included module declaring the counter, null for a counter of the edited scenario.
     */
    data class CounterValue(val counter: Counter?, val moduleName: String? = null): UiStaticOrCounterSelection()
    /**
     * @param condition the condition to get the position from, null if none is selected.
     * @param hasAvailableConditions false if the edited event has no detectable condition to select.
     */
    data class ConditionValue(
        val condition: ScreenCondition?,
        val positionType: UiConditionPositionTypeDropdownItem,
        val hasAvailableConditions: Boolean,
    ): UiStaticOrCounterSelection()
}

/** The selection state of a counter found in the edited scenario or one of its modules, null if not found. */
fun SelectableCounter?.toCounterValue(): UiStaticOrCounterSelection.CounterValue =
    UiStaticOrCounterSelection.CounterValue(counter = this?.counter, moduleName = this?.moduleName)

enum class UiOperandType {
    STATIC,
    COUNTER,
    CONDITION,
}

fun UiStaticOrCounterSelection.toDisplayValue(context: Context): String =
    when (this) {
        is UiStaticOrCounterSelection.CounterValue -> counter?.counterName ?: "?"
        is UiStaticOrCounterSelection.StaticValue -> value.toNaturalDisplayString()
        is UiStaticOrCounterSelection.ConditionValue ->
            context.getConditionOperandDisplayString(condition?.name, positionType.title)
    }
