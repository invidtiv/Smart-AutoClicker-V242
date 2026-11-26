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

import com.buzbuz.smartautoclicker.core.database.fork.ScenarioIncludeEntity
import com.buzbuz.smartautoclicker.core.database.fork.ScenarioMenuItemEntity

import org.json.JSONArray
import org.json.JSONObject

internal fun ScenarioIncludeEntity.toDomain(moduleName: String = this.moduleName): ScenarioInclude =
    ScenarioInclude(
        id = id,
        hostScenarioId = hostScenarioId,
        moduleScenarioId = moduleScenarioId,
        moduleName = moduleName,
        position = position,
        callCounter = callCounter,
        pauseHost = pauseHost,
        loadWhenCounter = loadWhenCounter,
        loadWhenValue = loadWhenValue,
    )

internal fun ScenarioInclude.toEntity(hostId: Long, position: Int): ScenarioIncludeEntity =
    ScenarioIncludeEntity(
        id = 0,
        hostScenarioId = hostId,
        moduleScenarioId = moduleScenarioId,
        moduleName = moduleName,
        position = position,
        callCounter = callCounter,
        pauseHost = pauseHost,
        loadWhenCounter = loadWhenCounter,
        loadWhenValue = loadWhenValue,
    )

internal fun ScenarioMenuItemEntity.toDomain(): MenuItem {
    val type = runCatching { MenuItemType.valueOf(type) }.getOrDefault(MenuItemType.SWITCH)
    var options = emptyList<MenuOption>()
    var min: Double? = null
    var max: Double? = null

    val json = this.options
    if (json != null) runCatching {
        when (type) {
            MenuItemType.CHOICE -> {
                val array = JSONArray(json)
                options = List(array.length()) { i ->
                    val obj = array.getJSONObject(i)
                    MenuOption(obj.getString("label"), obj.getDouble("value"))
                }
            }
            MenuItemType.NUMBER -> {
                val obj = JSONObject(json)
                min = if (obj.has("min") && !obj.isNull("min")) obj.getDouble("min") else null
                max = if (obj.has("max") && !obj.isNull("max")) obj.getDouble("max") else null
            }
            MenuItemType.SWITCH -> Unit
        }
    }.onFailure {
        options = emptyList()
        min = null
        max = null
    }

    return MenuItem(
        scenarioId = scenarioId,
        counterName = counterName,
        position = position,
        label = label,
        type = type,
        options = options,
        min = min,
        max = max,
        lastValue = lastValue,
    )
}

internal fun MenuItem.toEntity(scenarioId: Long, position: Int): ScenarioMenuItemEntity =
    ScenarioMenuItemEntity(
        scenarioId = scenarioId,
        counterName = counterName,
        position = position,
        label = label,
        type = type.name,
        options = encodeOptions(),
        lastValue = lastValue,
    )

private fun MenuItem.encodeOptions(): String? = when (type) {
    MenuItemType.SWITCH -> null
    MenuItemType.CHOICE -> JSONArray().apply {
        options.forEach { put(JSONObject().put("label", it.label).put("value", it.value)) }
    }.toString()
    MenuItemType.NUMBER -> JSONObject().apply {
        min?.let { put("min", it) }
        max?.let { put("max", it) }
    }.toString()
}
