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
package com.buzbuz.smartautoclicker.core.domain

import android.os.Build

import androidx.test.ext.junit.runners.AndroidJUnit4

import com.buzbuz.smartautoclicker.core.database.fork.ForkExtensionsDao
import com.buzbuz.smartautoclicker.core.database.fork.ScenarioIncludeEntity
import com.buzbuz.smartautoclicker.core.database.fork.ScenarioMenuItemEntity
import com.buzbuz.smartautoclicker.core.domain.data.ScenarioDataSource
import com.buzbuz.smartautoclicker.core.domain.model.extensions.MenuItem
import com.buzbuz.smartautoclicker.core.domain.model.extensions.MenuItemType
import com.buzbuz.smartautoclicker.core.domain.model.extensions.MenuOption
import com.buzbuz.smartautoclicker.core.domain.model.extensions.ScenarioInclude

import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.coVerifyOrder
import io.mockk.mockk
import io.mockk.slot

import kotlinx.coroutines.test.runTest

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
@Config(sdk = [Build.VERSION_CODES.Q])
class ScenarioExtensionsRepositoryTests {

    private lateinit var dao: ForkExtensionsDao
    private lateinit var dataSource: ScenarioDataSource
    private lateinit var repository: ScenarioExtensionsRepositoryImpl

    @Before
    fun setUp() {
        dao = mockk(relaxed = true)
        dataSource = mockk(relaxed = true)
        repository = ScenarioExtensionsRepositoryImpl(dao, dataSource)
    }

    private fun menuEntity(type: String, options: String?, lastValue: Double? = null) =
        ScenarioMenuItemEntity(1, "c", 0, "label", type, options, lastValue)

    @Test
    fun options_json_round_trips_for_choice_and_number() = runTest {
        val saved = slot<List<ScenarioMenuItemEntity>>()
        coEvery { dao.replaceMenuItems(1, capture(saved)) } returns Unit

        val choice = MenuItem(1, "map", 5, "Map", MenuItemType.CHOICE, options = listOf(MenuOption("B3", 3.0), MenuOption("B4", 4.5)))
        val number = MenuItem(1, "n", 6, "Count", MenuItemType.NUMBER, min = 0.0, max = 50.0)
        val onlyMax = MenuItem(1, "m", 7, "Max", MenuItemType.NUMBER, max = 9.0)
        val switch = MenuItem(1, "s", 8, "Sw", MenuItemType.SWITCH)
        repository.setMenuItems(1, listOf(choice, number, onlyMax, switch))

        assertNull(saved.captured[3].options)
        coEvery { dao.getMenuItems(1) } returns saved.captured
        val loaded = repository.getMenuItems(1)

        assertEquals(choice.copy(position = 0), loaded[0])
        assertEquals(number.copy(position = 1), loaded[1])
        assertEquals(onlyMax.copy(position = 2), loaded[2])
        assertEquals(switch.copy(position = 3), loaded[3])
    }

    @Test
    fun bad_options_json_gives_empty_options() = runTest {
        coEvery { dao.getMenuItems(1) } returns listOf(
            menuEntity("CHOICE", "{not json"),
            menuEntity("NUMBER", "[1,2"),
            menuEntity("CHOICE", "[{\"label\":\"x\"}]"),
        )

        val items = repository.getMenuItems(1)

        items.forEach {
            assertTrue(it.options.isEmpty())
            assertNull(it.min)
            assertNull(it.max)
        }
    }

    @Test
    fun rememberAnswers_sets_last_value_per_counter() = runTest {
        repository.rememberAnswers(4, mapOf("a" to 1.0, "b" to 2.5))

        coVerify(exactly = 1) { dao.setLastValue(4, "a", 1.0) }
        coVerify(exactly = 1) { dao.setLastValue(4, "b", 2.5) }
    }

    @Test
    fun onScenarioDeleted_deletes_own_rows_and_unlinks_as_module() = runTest {
        repository.onScenarioDeleted(7, "Mod")

        coVerify { dao.deleteIncludesOfHost(7) }
        coVerify { dao.deleteMenuItems(7) }
        coVerify { dao.unlinkModule(7) }
    }

    @Test
    fun onScenarioDeleted_refreshes_module_name_before_unlink() = runTest {
        repository.onScenarioDeleted(7, "Renamed")

        coVerifyOrder {
            dao.renameModule(7, "Renamed")
            dao.unlinkModule(7)
        }
    }

    @Test
    fun onScenarioCopied_copies_rows_without_last_value() = runTest {
        val include = ScenarioIncludeEntity(3, 1, 20, "Mod", 0, "call", false, "lw", 2.0)
        coEvery { dao.getIncludes(1) } returns listOf(include)
        coEvery { dao.getMenuItems(1) } returns listOf(menuEntity("SWITCH", null, lastValue = 1.0))

        repository.onScenarioCopied(1, 2)

        coVerify { dao.replaceIncludes(2, listOf(include.copy(id = 0, hostScenarioId = 2))) }
        coVerify { dao.replaceMenuItems(2, listOf(menuEntity("SWITCH", null).copy(scenarioId = 2, lastValue = null))) }
    }

    @Test
    fun setIncludes_renumbers_positions_from_zero() = runTest {
        val saved = slot<List<ScenarioIncludeEntity>>()
        coEvery { dao.replaceIncludes(5, capture(saved)) } returns Unit

        repository.setIncludes(5, listOf(
            ScenarioInclude(hostScenarioId = 99, moduleScenarioId = 1, moduleName = "A", position = 7),
            ScenarioInclude(hostScenarioId = 99, moduleScenarioId = null, moduleName = "B", position = 3),
        ))

        assertEquals(listOf(0, 1), saved.captured.map { it.position })
        assertEquals(listOf(5L, 5L), saved.captured.map { it.hostScenarioId })
        assertEquals(listOf("A", "B"), saved.captured.map { it.moduleName })
    }

    @Test
    fun getIncludes_uses_current_module_name_when_resolved() = runTest {
        coEvery { dao.getIncludes(1) } returns listOf(
            ScenarioIncludeEntity(1, 1, 20, "Old", 0),
            ScenarioIncludeEntity(2, 1, null, "Pending", 1),
        )
        coEvery { dataSource.getScenario(20) } returns mockk(relaxed = true) {
            io.mockk.every { scenario.name } returns "New"
        }

        assertEquals(listOf("New", "Pending"), repository.getIncludes(1).map { it.moduleName })
    }
}
