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
package com.buzbuz.smartautoclicker.core.database.fork

import android.content.Context
import android.os.Build
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
@Config(sdk = [Build.VERSION_CODES.Q])
class ForkExtensionsDaoTests {

    private lateinit var database: ForkExtensionsDatabase
    private lateinit var dao: ForkExtensionsDao

    @Before
    fun setUp() {
        database = Room.inMemoryDatabaseBuilder(
            ApplicationProvider.getApplicationContext<Context>(),
            ForkExtensionsDatabase::class.java,
        ).allowMainThreadQueries().build()
        dao = database.dao()
    }

    @After
    fun tearDown() {
        database.close()
    }

    private fun include(host: Long, module: Long?, name: String, position: Int) =
        ScenarioIncludeEntity(hostScenarioId = host, moduleScenarioId = module, moduleName = name, position = position)

    private fun item(scenario: Long, counter: String, position: Int, last: Double? = null) =
        ScenarioMenuItemEntity(scenario, counter, position, "label $counter", "SWITCH", null, last)

    @Test
    fun replaceIncludes_replaces_and_orders_by_position() = runBlocking {
        dao.replaceIncludes(1, listOf(include(1, 10, "a", 1), include(1, 11, "b", 0)))
        assertEquals(listOf("b", "a"), dao.getIncludes(1).map { it.moduleName })

        dao.replaceIncludes(1, listOf(include(1, 12, "c", 0)))
        val result = dao.getIncludes(1)
        assertEquals(listOf("c"), result.map { it.moduleName })
        assertEquals(true, result.single().pauseHost)
    }

    @Test
    fun replaceMenuItems_replaces_and_orders_by_position() = runBlocking {
        dao.replaceMenuItems(1, listOf(item(1, "x", 1), item(1, "y", 0)))
        assertEquals(listOf("y", "x"), dao.getMenuItems(1).map { it.counterName })

        dao.replaceMenuItems(1, listOf(item(1, "z", 0)))
        assertEquals(listOf("z"), dao.getMenuItems(1).map { it.counterName })
    }

    @Test
    fun setLastValue_updates_only_that_item() = runBlocking {
        dao.replaceMenuItems(1, listOf(item(1, "x", 0), item(1, "y", 1)))
        dao.replaceMenuItems(2, listOf(item(2, "x", 0)))

        dao.setLastValue(1, "x", 4.5)

        val items = dao.getMenuItems(1).associateBy { it.counterName }
        assertEquals(4.5, items.getValue("x").lastValue!!, 0.0)
        assertNull(items.getValue("y").lastValue)
        assertNull(dao.getMenuItems(2).single().lastValue)
    }

    @Test
    fun unlinkModule_keeps_row_and_name_with_null_id() = runBlocking {
        dao.replaceIncludes(1, listOf(include(1, 10, "a", 0), include(1, 11, "b", 1)))

        dao.unlinkModule(10)

        val result = dao.getIncludes(1)
        assertEquals(2, result.size)
        assertNull(result[0].moduleScenarioId)
        assertEquals("a", result[0].moduleName)
        assertEquals(11L, result[1].moduleScenarioId)
    }

    @Test
    fun renameModule_updates_only_rows_linked_to_that_module() = runBlocking {
        dao.replaceIncludes(1, listOf(include(1, 10, "a", 0), include(1, 11, "b", 1), include(1, null, "a", 2)))

        dao.renameModule(10, "renamed")

        val result = dao.getIncludes(1)
        assertEquals("renamed", result[0].moduleName)
        assertEquals("b", result[1].moduleName)
        assertEquals("a", result[2].moduleName)
    }

    @Test
    fun linkPendingIncludes_links_only_null_rows_with_that_name() = runBlocking {
        dao.replaceIncludes(1, listOf(include(1, null, "a", 0), include(1, null, "b", 1), include(1, 99, "a", 2)))

        dao.linkPendingIncludes("a", 10)

        val result = dao.getIncludes(1)
        assertEquals(10L, result[0].moduleScenarioId)
        assertNull(result[1].moduleScenarioId)
        assertEquals(99L, result[2].moduleScenarioId)
    }

    @Test
    fun deleteIncludesOfHost_leaves_other_hosts() = runBlocking {
        dao.replaceIncludes(1, listOf(include(1, 10, "a", 0)))
        dao.replaceIncludes(2, listOf(include(2, 10, "a", 0)))

        dao.deleteIncludesOfHost(1)

        assertEquals(0, dao.getIncludes(1).size)
        assertEquals(1, dao.getIncludes(2).size)
    }
}
