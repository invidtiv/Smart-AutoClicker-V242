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

import android.content.Context

import com.buzbuz.smartautoclicker.core.domain.IRepository
import com.buzbuz.smartautoclicker.core.domain.ScenarioExtensionsRepository
import com.buzbuz.smartautoclicker.core.domain.model.counter.Counter
import com.buzbuz.smartautoclicker.core.domain.model.extensions.MenuItem
import com.buzbuz.smartautoclicker.core.domain.model.extensions.MenuItemType
import com.buzbuz.smartautoclicker.core.processing.domain.StartResult
import com.buzbuz.smartautoclicker.feature.smart.config.R

/** A launch menu item that can be shown, with the saved counter it sets. */
internal data class LaunchMenuEntry(
    val item: MenuItem,
    val counter: Counter,
)

/**
 * Load the launch menu items of a scenario that can be shown to the user, in order.
 *
 * Items whose counter no longer exists in the saved scenario are hidden, as are CHOICE items without any option (there
 * is nothing to pick).
 */
internal suspend fun loadLaunchMenuEntries(
    scenarioId: Long,
    repository: IRepository,
    extensionsRepository: ScenarioExtensionsRepository,
): List<LaunchMenuEntry> {
    val items = extensionsRepository.getMenuItems(scenarioId)
    if (items.isEmpty()) return emptyList()

    val counters = repository.getCounters(scenarioId).associateBy { it.counterName }
    return items.mapNotNull { item ->
        val counter = counters[item.counterName] ?: return@mapNotNull null
        if (item.type == MenuItemType.CHOICE && item.options.isEmpty()) return@mapNotNull null
        LaunchMenuEntry(item, counter)
    }
}

/** @return the message to show to the user for a start that failed, or null if the scenario has started. */
fun Context.getStartErrorMessage(result: StartResult): String? =
    when (result) {
        StartResult.Started -> null
        StartResult.ScenarioNotFound -> getString(R.string.message_start_error_generic)
        is StartResult.MissingModules ->
            getString(R.string.message_start_error_missing_modules, result.names.joinToString(", "))
    }
