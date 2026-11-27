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
package com.buzbuz.smartautoclicker.feature.backup

import android.os.Build

import androidx.test.ext.junit.runners.AndroidJUnit4

import com.buzbuz.smartautoclicker.core.database.DATABASE_VERSION
import com.buzbuz.smartautoclicker.core.database.entity.CompleteScenario
import com.buzbuz.smartautoclicker.core.database.entity.ScenarioEntity
import com.buzbuz.smartautoclicker.feature.backup.data.smart.BackupInclude
import com.buzbuz.smartautoclicker.feature.backup.data.smart.BackupMenuItem
import com.buzbuz.smartautoclicker.feature.backup.data.smart.BackupMenuOption
import com.buzbuz.smartautoclicker.feature.backup.data.smart.ScenarioBackup
import com.buzbuz.smartautoclicker.feature.backup.data.smart.ScenarioSerializer
import com.buzbuz.smartautoclicker.feature.backup.domain.BackupExportPlanner
import com.buzbuz.smartautoclicker.feature.backup.domain.BackupImportPlanner
import com.buzbuz.smartautoclicker.feature.backup.domain.ExistingScenario
import com.buzbuz.smartautoclicker.feature.backup.domain.ImportCandidate

import kotlinx.coroutines.test.runTest

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

import java.io.ByteArrayOutputStream

@RunWith(AndroidJUnit4::class)
@Config(sdk = [Build.VERSION_CODES.Q])
class ScenarioBackupExtensionsTests {

    private val serializer = ScenarioSerializer()

    private fun scenario(name: String = "host") =
        CompleteScenario(ScenarioEntity(id = 1, name = name, detectionQuality = 600), emptyList(), emptyList())

    private fun deserialize(json: String) = serializer.deserialize(json.byteInputStream())

    private fun serialize(backup: ScenarioBackup): String =
        ByteArrayOutputStream().also { serializer.serialize(backup, it) }.toString(Charsets.UTF_8)

    private val sampleMenu = BackupMenuItem(
        counterName = "mode", position = 0, label = "Mode", type = "CHOICE",
        options = listOf(BackupMenuOption("Easy", 1.0), BackupMenuOption("Hard", 2.0)),
        min = null, max = 5.0,
    )

    private val sampleInclude = BackupInclude(
        moduleName = "login", position = 0, callCounter = "calls", pauseHost = false,
        loadWhenCounter = "mode", loadWhenValue = 2.0,
    )

    // ---- Serializer

    @Test
    fun serializer_reads_menu_and_includes() {
        val json = """{"version":$DATABASE_VERSION,"screenWidth":10,"screenHeight":20,
            "scenario":{"scenario":{"id":1,"name":"host","detectionQuality":600},"events":[],"counters":[]},
            "menu":[{"counterName":"mode","position":0,"label":"Mode","type":"CHOICE",
                     "options":[{"label":"Easy","value":1.0},{"label":"Hard","value":2.0}],"max":5.0}],
            "includes":[{"moduleName":"login","position":0,"callCounter":"calls","pauseHost":false,
                         "loadWhenCounter":"mode","loadWhenValue":2.0}]}"""

        val backup = deserialize(json)!!

        assertEquals(listOf(sampleMenu), backup.menu)
        assertEquals(listOf(sampleInclude), backup.includes)
    }

    @Test
    fun serializer_without_fields_gives_empty_lists() {
        val backup = deserialize(
            """{"version":$DATABASE_VERSION,"screenWidth":10,"screenHeight":20,
            "scenario":{"scenario":{"id":1,"name":"host","detectionQuality":600},"events":[],"counters":[]}}"""
        )!!

        assertTrue(backup.menu.isEmpty())
        assertTrue(backup.includes.isEmpty())
    }

    @Test
    fun serializer_writes_fields_and_omits_last_value() {
        val text = serialize(
            ScenarioBackup(DATABASE_VERSION, 10, 20, scenario(), listOf(sampleMenu), listOf(sampleInclude))
        )

        assertTrue(text.contains("\"menu\""))
        assertTrue(text.contains("\"includes\""))
        assertTrue(text.contains("\"moduleName\":\"login\""))
        assertTrue(text.contains("\"counterName\":\"mode\""))
        assertFalse(text.contains("lastValue"))
        assertFalse(text.contains("moduleScenarioId"))

        // Round trip
        val backup = deserialize(text)!!
        assertEquals(listOf(sampleMenu), backup.menu)
        assertEquals(listOf(sampleInclude), backup.includes)
        assertEquals("host", backup.scenario.scenario.name)
    }

    @Test
    fun malformed_menu_array_gives_empty_list_and_scenario_still_imports() {
        val backup = deserialize(
            """{"version":$DATABASE_VERSION,"screenWidth":10,"screenHeight":20,
            "scenario":{"scenario":{"id":1,"name":"host","detectionQuality":600},"events":[],"counters":[]},
            "menu":"oops","includes":{"not":"an array"}}"""
        )

        assertNotNull(backup)
        assertTrue(backup!!.menu.isEmpty())
        assertTrue(backup.includes.isEmpty())
        assertEquals("host", backup.scenario.scenario.name)
    }

    @Test
    fun unknown_menu_type_is_skipped() {
        val backup = deserialize(
            """{"version":$DATABASE_VERSION,"screenWidth":10,"screenHeight":20,
            "scenario":{"scenario":{"id":1,"name":"host","detectionQuality":600},"events":[],"counters":[]},
            "menu":[{"counterName":"a","position":0,"label":"A","type":"SLIDER"},
                    {"counterName":"b","position":1,"label":"B","type":"SWITCH"}]}"""
        )!!

        assertEquals(listOf("b"), backup.menu.map { it.counterName })
    }

    @Test
    fun compat_version_backup_still_reads_menu_and_includes() {
        val backup = deserialize(
            """{"version":25,"screenWidth":10,"screenHeight":20,
            "scenario":{"scenario":{"id":1,"name":"old","detectionQuality":600},"events":[],"counters":[]},
            "menu":[{"counterName":"b","position":0,"label":"B","type":"SWITCH"}],
            "includes":[{"moduleName":"login","position":0}]}"""
        )!!

        assertEquals("old", backup.scenario.scenario.name)
        assertEquals(listOf("b"), backup.menu.map { it.counterName })
        assertEquals(listOf("login"), backup.includes.map { it.moduleName })
        assertTrue(backup.includes.single().pauseHost)
    }

    // ---- Import planner

    private val HOST_ID = 100L

    private fun inc(name: String) = BackupInclude(moduleName = name, position = 0)

    @Test
    fun import_reuses_existing_module_by_name() {
        val candidates = listOf(
            ImportCandidate("host", listOf(inc("login"))),
            ImportCandidate("login", emptyList()),
        )
        val plan = BackupImportPlanner.plan(
            candidates,
            listOf(ExistingScenario(5, "login"), ExistingScenario(9, "login")),
        )

        assertEquals(setOf(1), plan.reusedIndexes)
        assertEquals(listOf(0), plan.insertOrder)
        assertEquals(listOf("login"), plan.reusedModuleNames)
        // Most recently created existing one (highest id) is used
        assertEquals(9L, plan.resolve(HOST_ID, listOf(inc("login")), emptyMap()).single().second)
    }

    @Test
    fun import_links_include_to_module_in_same_zip() {
        val candidates = listOf(
            ImportCandidate("host", listOf(inc("login"))),
            ImportCandidate("login", emptyList()),
        )
        val plan = BackupImportPlanner.plan(candidates, emptyList())

        // Modules (no includes) are inserted before hosts
        assertEquals(listOf(1, 0), plan.insertOrder)
        assertTrue(plan.reusedIndexes.isEmpty())
        assertEquals(42L, plan.resolve(HOST_ID, listOf(inc("login")), mapOf("login" to 42L)).single().second)
    }

    @Test
    fun zip_inserted_module_wins_over_existing_one_when_not_reused() {
        // Same name exists but nothing in the zip references it: inserted, and a host resolves to the new copy.
        val plan = BackupImportPlanner.plan(
            listOf(ImportCandidate("a", emptyList())),
            listOf(ExistingScenario(3, "a")),
        )
        assertEquals(7L, plan.resolve(HOST_ID, listOf(inc("a")), mapOf("a" to 7L)).single().second)
    }

    @Test
    fun import_keeps_unresolved_include_by_name() {
        val candidates = listOf(ImportCandidate("host", listOf(inc("ghost"))))
        val plan = BackupImportPlanner.plan(candidates, emptyList())

        val resolved = plan.resolve(HOST_ID, candidates[0].includes, emptyMap()).single()
        assertNull(resolved.second)
        assertEquals("ghost", resolved.first.moduleName)
    }

    @Test
    fun include_naming_the_host_itself_is_not_linked_to_the_host() {
        val candidates = listOf(ImportCandidate("host", listOf(inc("host"))))
        val plan = BackupImportPlanner.plan(candidates, listOf(ExistingScenario(3, "host")))

        // The host was just inserted with HOST_ID, under its own name: the include must not point at it.
        assertEquals(3L, plan.resolve(HOST_ID, candidates[0].includes, mapOf("host" to HOST_ID)).single().second)

        val alone = BackupImportPlanner.plan(candidates, emptyList())
        assertNull(alone.resolve(HOST_ID, candidates[0].includes, mapOf("host" to HOST_ID)).single().second)
    }

    @Test
    fun reuse_requires_being_referenced_as_module_in_same_zip() {
        val candidates = listOf(
            ImportCandidate("login", emptyList()),
            ImportCandidate("other", emptyList()),
        )
        val plan = BackupImportPlanner.plan(candidates, listOf(ExistingScenario(5, "login")))

        assertTrue(plan.reusedIndexes.isEmpty())
        assertTrue(plan.reusedModuleNames.isEmpty())
        assertEquals(listOf(0, 1), plan.insertOrder)
    }

    // ---- Export planner

    @Test
    fun export_adds_modules_of_selected_host() = runTest {
        val modules = mapOf(1L to listOf(10L, 11L), 2L to listOf(10L), 10L to listOf(99L))

        val exported = BackupExportPlanner.withModules(listOf(1L, 2L, 11L)) { modules[it] ?: emptyList() }

        // Modules added once, already selected ones not duplicated, no recursion into modules of modules.
        assertEquals(listOf(1L, 2L, 11L, 10L), exported)
    }
}
