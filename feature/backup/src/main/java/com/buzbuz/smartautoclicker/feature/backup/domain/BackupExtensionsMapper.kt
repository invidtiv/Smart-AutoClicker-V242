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
package com.buzbuz.smartautoclicker.feature.backup.domain

import com.buzbuz.smartautoclicker.core.domain.model.extensions.MenuItem
import com.buzbuz.smartautoclicker.core.domain.model.extensions.MenuItemType
import com.buzbuz.smartautoclicker.core.domain.model.extensions.MenuOption
import com.buzbuz.smartautoclicker.core.domain.model.extensions.ScenarioInclude
import com.buzbuz.smartautoclicker.feature.backup.data.smart.BackupInclude
import com.buzbuz.smartautoclicker.feature.backup.data.smart.BackupMenuItem
import com.buzbuz.smartautoclicker.feature.backup.data.smart.BackupMenuOption

/** Maps a menu item to its backup file form. The last used value is never exported. */
internal fun MenuItem.toBackup(): BackupMenuItem =
    BackupMenuItem(
        counterName = counterName,
        position = position,
        label = label,
        type = type.name,
        options = options.map { BackupMenuOption(it.label, it.value) },
        min = min,
        max = max,
    )

/** Maps an include to its backup file form. The module is referred to by name, never by database id. */
internal fun ScenarioInclude.toBackup(): BackupInclude =
    BackupInclude(
        moduleName = moduleName,
        position = position,
        callCounter = callCounter,
        pauseHost = pauseHost,
        loadWhenCounter = loadWhenCounter,
        loadWhenValue = loadWhenValue,
    )

/** @return the menu item of the scenario [scenarioId], or null if its type is unknown. */
internal fun BackupMenuItem.toDomain(scenarioId: Long): MenuItem? {
    val menuType = MenuItemType.entries.firstOrNull { it.name == type } ?: return null
    return MenuItem(
        scenarioId = scenarioId,
        counterName = counterName,
        position = position,
        label = label,
        type = menuType,
        options = options.map { MenuOption(it.label, it.value) },
        min = min,
        max = max,
        lastValue = null,
    )
}

/** @return the include of the host [hostScenarioId], pointing at [moduleScenarioId] or pending if it is null. */
internal fun BackupInclude.toDomain(hostScenarioId: Long, moduleScenarioId: Long?): ScenarioInclude =
    ScenarioInclude(
        hostScenarioId = hostScenarioId,
        moduleScenarioId = moduleScenarioId,
        moduleName = moduleName,
        position = position,
        callCounter = callCounter,
        pauseHost = pauseHost,
        loadWhenCounter = loadWhenCounter,
        loadWhenValue = loadWhenValue,
    )
