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

import android.os.Build

import androidx.test.ext.junit.runners.AndroidJUnit4

import com.buzbuz.smartautoclicker.core.base.identifier.Identifier
import com.buzbuz.smartautoclicker.core.domain.model.counter.Counter
import com.buzbuz.smartautoclicker.core.domain.model.extensions.MenuItem
import com.buzbuz.smartautoclicker.core.domain.model.extensions.MenuItemType
import com.buzbuz.smartautoclicker.core.domain.model.extensions.MenuOption
import com.buzbuz.smartautoclicker.core.domain.model.extensions.ScenarioInclude

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
@Config(sdk = [Build.VERSION_CODES.Q])
class ScenarioQueryJsonTests {

    private fun counter(name: String, default: Double) =
        Counter(counterName = name, defaultValue = default, scenarioId = Identifier(databaseId = 1))

    @Test
    fun empty_lists_give_empty_arrays() {
        val json = buildScenarioExtensionsJson(emptyList(), emptyList(), emptyList())

        assertEquals(0, json.getJSONArray("menu").length())
        assertEquals(0, json.getJSONArray("includes").length())
    }

    @Test
    fun menu_item_carries_default_from_counter() {
        val menu = listOf(
            MenuItem(scenarioId = 1, counterName = "ads", position = 0, label = "Watch ads", type = MenuItemType.SWITCH),
            MenuItem(
                scenarioId = 1, counterName = "building", position = 1, label = "Building", type = MenuItemType.CHOICE,
                options = listOf(MenuOption("Farm", 1.0), MenuOption("Mine", 2.0)),
            ),
            MenuItem(
                scenarioId = 1, counterName = "loops", position = 2, label = "Loops", type = MenuItemType.NUMBER,
                min = 1.0, max = 50.0,
            ),
        )
        val counters = listOf(counter("ads", 1.0), counter("building", 2.0), counter("loops", 20.0))

        val items = buildScenarioExtensionsJson(menu, emptyList(), counters).getJSONArray("menu")

        assertEquals(3, items.length())
        val ads = items.getJSONObject(0)
        assertEquals("ads", ads.getString("counter"))
        assertEquals("Watch ads", ads.getString("label"))
        assertEquals("SWITCH", ads.getString("type"))
        assertEquals(0, ads.getJSONArray("options").length())
        assertTrue(ads.isNull("min"))
        assertTrue(ads.isNull("max"))
        assertEquals(1.0, ads.getDouble("default"), 0.0)

        val building = items.getJSONObject(1)
        assertEquals("CHOICE", building.getString("type"))
        assertEquals(2.0, building.getDouble("default"), 0.0)
        val options = building.getJSONArray("options")
        assertEquals(2, options.length())
        assertEquals("Farm", options.getJSONObject(0).getString("label"))
        assertEquals(1.0, options.getJSONObject(0).getDouble("value"), 0.0)
        assertEquals("Mine", options.getJSONObject(1).getString("label"))

        val loops = items.getJSONObject(2)
        assertEquals("NUMBER", loops.getString("type"))
        assertEquals(1.0, loops.getDouble("min"), 0.0)
        assertEquals(50.0, loops.getDouble("max"), 0.0)
        assertEquals(20.0, loops.getDouble("default"), 0.0)
    }

    @Test
    fun menu_item_for_deleted_counter_is_omitted() {
        val menu = listOf(
            MenuItem(scenarioId = 1, counterName = "gone", position = 0, label = "Gone", type = MenuItemType.SWITCH),
            MenuItem(scenarioId = 1, counterName = "ads", position = 1, label = "Ads", type = MenuItemType.SWITCH),
        )

        val items = buildScenarioExtensionsJson(menu, emptyList(), listOf(counter("ads", 0.0))).getJSONArray("menu")

        assertEquals(1, items.length())
        assertEquals("ads", items.getJSONObject(0).getString("counter"))
    }

    @Test
    fun unresolved_include_is_marked_not_resolved() {
        val includes = listOf(
            ScenarioInclude(
                hostScenarioId = 1, moduleScenarioId = 7, moduleName = "Ads", position = 0,
                callCounter = "ad.run", pauseHost = false,
            ),
            ScenarioInclude(hostScenarioId = 1, moduleScenarioId = null, moduleName = "Shop", position = 1),
        )

        val items = buildScenarioExtensionsJson(emptyList(), includes, emptyList()).getJSONArray("includes")

        assertEquals(2, items.length())
        val ads = items.getJSONObject(0)
        assertEquals("Ads", ads.getString("module"))
        assertTrue(ads.getBoolean("resolved"))
        assertEquals("ad.run", ads.getString("callCounter"))
        assertEquals(false, ads.getBoolean("pauseHost"))

        val shop = items.getJSONObject(1)
        assertEquals("Shop", shop.getString("module"))
        assertEquals(false, shop.getBoolean("resolved"))
        assertTrue(shop.isNull("callCounter"))
        assertEquals(true, shop.getBoolean("pauseHost"))
    }

    @Test
    fun non_finite_values_are_written_as_null() {
        val menu = listOf(
            MenuItem(
                scenarioId = 1, counterName = "n", position = 0, label = "N", type = MenuItemType.NUMBER,
                min = Double.NEGATIVE_INFINITY, max = Double.NaN,
            ),
            MenuItem(
                scenarioId = 1, counterName = "c", position = 1, label = "C", type = MenuItemType.CHOICE,
                options = listOf(MenuOption("Bad", Double.POSITIVE_INFINITY)),
            ),
        )
        val counters = listOf(counter("n", Double.NaN), counter("c", Double.POSITIVE_INFINITY))

        val json = buildScenarioExtensionsJson(menu, emptyList(), counters)
        val items = json.getJSONArray("menu")

        val number = items.getJSONObject(0)
        assertTrue(number.isNull("min"))
        assertTrue(number.isNull("max"))
        assertTrue(number.isNull("default"))
        assertTrue(items.getJSONObject(1).getJSONArray("options").getJSONObject(0).isNull("value"))
        // Serializing must not throw either
        JSONObject(json.toString())
    }
}
