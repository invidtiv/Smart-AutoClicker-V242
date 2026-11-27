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
package com.buzbuz.smartautoclicker

import com.buzbuz.smartautoclicker.core.domain.model.counter.Counter
import com.buzbuz.smartautoclicker.core.domain.model.extensions.MenuItem
import com.buzbuz.smartautoclicker.core.domain.model.extensions.ScenarioInclude

import org.json.JSONArray
import org.json.JSONObject

/**
 * Build the launch menu and modules part of a smart scenario in the LIST_SCENARIOS answer.
 *
 * - `menu`: `{counter, label, type, options:[{label,value}], min, max, default}`. `default` is the counter default
 * value. An item whose counter no longer exists is omitted. `options` is always an array. `min` and `max` are null
 * when absent.
 * - `includes`: `{module, resolved, callCounter, pauseHost}`. `callCounter` is null when absent.
 *
 * Non finite numbers are written as null: [JSONObject.put] throws on them.
 */
internal fun buildScenarioExtensionsJson(
    menu: List<MenuItem>,
    includes: List<ScenarioInclude>,
    counters: List<Counter>,
): JSONObject {
    val defaults = counters.associate { it.counterName to it.defaultValue }

    val menuJson = JSONArray()
    menu.forEach { item ->
        val default = defaults[item.counterName] ?: return@forEach

        val options = JSONArray()
        item.options.forEach { option ->
            options.put(JSONObject().put("label", option.label).put("value", option.value.toJsonNumber()))
        }

        menuJson.put(
            JSONObject()
                .put("counter", item.counterName)
                .put("label", item.label)
                .put("type", item.type.name)
                .put("options", options)
                .put("min", item.min.toJsonNumber())
                .put("max", item.max.toJsonNumber())
                .put("default", default.toJsonNumber())
        )
    }

    val includesJson = JSONArray()
    includes.forEach { include ->
        includesJson.put(
            JSONObject()
                .put("module", include.moduleName)
                .put("resolved", include.moduleScenarioId != null)
                .put("callCounter", include.callCounter ?: JSONObject.NULL)
                .put("pauseHost", include.pauseHost)
        )
    }

    return JSONObject().put("menu", menuJson).put("includes", includesJson)
}

private fun Double?.toJsonNumber(): Any =
    if (this == null || !isFinite()) JSONObject.NULL else this
