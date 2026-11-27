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
package com.buzbuz.smartautoclicker.core.processing.tests.assembly

import android.os.Build

import androidx.test.ext.junit.runners.AndroidJUnit4

import com.buzbuz.smartautoclicker.core.base.identifier.Identifier
import com.buzbuz.smartautoclicker.core.domain.IRepository
import com.buzbuz.smartautoclicker.core.domain.ScenarioExtensionsRepository
import com.buzbuz.smartautoclicker.core.domain.model.counter.Counter
import com.buzbuz.smartautoclicker.core.domain.model.event.ScreenEvent
import com.buzbuz.smartautoclicker.core.domain.model.event.TriggerEvent
import com.buzbuz.smartautoclicker.core.domain.model.extensions.MenuItem
import com.buzbuz.smartautoclicker.core.domain.model.extensions.MenuItemType
import com.buzbuz.smartautoclicker.core.domain.model.extensions.ScenarioInclude
import com.buzbuz.smartautoclicker.core.domain.model.scenario.Scenario
import com.buzbuz.smartautoclicker.core.processing.data.assembly.AssembledRun
import com.buzbuz.smartautoclicker.core.processing.data.assembly.AssemblyResult
import com.buzbuz.smartautoclicker.core.processing.data.assembly.RunAssembler

import io.mockk.coEvery
import io.mockk.mockk

import kotlinx.coroutines.test.runTest

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/** Tests for [RunAssembler]. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [Build.VERSION_CODES.Q])
class RunAssemblerTests {

    private companion object {
        private const val SCENARIO_ID = 1L
        private const val MODULE_ID = 2L
        private const val MODULE2_ID = 3L
        private val SCENARIO_IDENTIFIER = Identifier(databaseId = SCENARIO_ID)
        private val MODULE_IDENTIFIER = Identifier(databaseId = MODULE_ID)
        private val MODULE2_IDENTIFIER = Identifier(databaseId = MODULE2_ID)
        private val TEST_SCENARIO = Scenario(id = SCENARIO_IDENTIFIER, name = "Test", detectionQuality = 960)
        private val COUNTER_A = Counter("a", 0.0, SCENARIO_IDENTIFIER)
        private val COUNTER_B = Counter("b", 5.0, SCENARIO_IDENTIFIER)

        private fun screenEvent(id: Long, scenario: Identifier, priority: Int, enabled: Boolean = true) = ScreenEvent(
            id = Identifier(databaseId = id), scenarioId = scenario, name = "e$id", conditionOperator = 1,
            enabledOnStart = enabled, priority = priority, keepDetecting = false, cooldownMs = 0,
        )

        private fun triggerEvent(id: Long, scenario: Identifier, enabled: Boolean = true) = TriggerEvent(
            id = Identifier(databaseId = id), scenarioId = scenario, name = "t$id", conditionOperator = 1,
            enabledOnStart = enabled,
        )

        private fun include(
            module: Long?, name: String = "m", position: Int = 0, call: String? = null,
            whenCounter: String? = null, whenValue: Double? = null,
        ) = ScenarioInclude(
            hostScenarioId = SCENARIO_ID, moduleScenarioId = module, moduleName = name, position = position,
            callCounter = call, loadWhenCounter = whenCounter, loadWhenValue = whenValue,
        )

        private fun menu(counter: String, last: Double?) = MenuItem(
            scenarioId = SCENARIO_ID, counterName = counter, position = 0, label = counter,
            type = MenuItemType.NUMBER, lastValue = last,
        )
    }

    private val hostScreen = listOf(
        screenEvent(10, SCENARIO_IDENTIFIER, 0),
        screenEvent(11, SCENARIO_IDENTIFIER, 1),
    )
    private val hostTrigger = listOf(triggerEvent(12, SCENARIO_IDENTIFIER))
    private val mockRepository: IRepository = mockk()
    private val mockExtensions: ScenarioExtensionsRepository = mockk()

    private lateinit var assembler: RunAssembler

    @Before
    fun setUp() {
        coEvery { mockRepository.getScenario(SCENARIO_ID) } returns TEST_SCENARIO
        coEvery { mockRepository.getScreenEvents(SCENARIO_ID) } returns hostScreen
        coEvery { mockRepository.getTriggerEvents(SCENARIO_ID) } returns hostTrigger
        coEvery { mockRepository.getCounters(SCENARIO_ID) } returns listOf(COUNTER_A, COUNTER_B)
        coEvery { mockExtensions.getIncludes(SCENARIO_ID) } returns emptyList()
        coEvery { mockExtensions.getMenuItems(SCENARIO_ID) } returns emptyList()
        assembler = RunAssembler(mockRepository, mockExtensions)
    }

    private fun setupModule(
        id: Long, identifier: Identifier, name: String = "Module", firstEventId: Long = id * 100,
        screenEnabled: List<Boolean> = listOf(true, false), counters: List<Counter> = emptyList(),
    ) {
        coEvery { mockRepository.getScenario(id) } returns Scenario(id = identifier, name = name, detectionQuality = 960)
        coEvery { mockRepository.getScreenEvents(id) } returns screenEnabled.mapIndexed { i, enabled ->
            screenEvent(firstEventId + i, identifier, priority = i, enabled = enabled)
        }
        coEvery { mockRepository.getTriggerEvents(id) } returns
                listOf(triggerEvent(firstEventId + 50, identifier, enabled = true))
        coEvery { mockRepository.getCounters(id) } returns counters
    }

    private suspend fun run(options: Map<String, Double> = emptyMap()): AssembledRun =
        (assembler.assemble(SCENARIO_ID, options) as AssemblyResult.Success).run

    @Test
    fun unknown_scenario_returns_not_found() = runTest {
        coEvery { mockRepository.getScenario(SCENARIO_ID) } returns null

        assertEquals(AssemblyResult.ScenarioNotFound, assembler.assemble(SCENARIO_ID))
    }

    @Test
    fun no_options_returns_repository_data_as_is() = runTest {
        val run = run()

        assertEquals(TEST_SCENARIO, run.scenario)
        assertEquals(hostScreen, run.screenEvents)
        assertEquals(hostTrigger, run.triggerEvents)
        assertEquals(listOf(COUNTER_A, COUNTER_B), run.counters)
        assertTrue(run.modules.isEmpty())
    }

    @Test
    fun option_overrides_matching_counter_start() = runTest {
        val run = run(mapOf("b" to 9.0))

        assertEquals(listOf(COUNTER_A, COUNTER_B.copy(defaultValue = 9.0)), run.counters)
        assertEquals(SCENARIO_IDENTIFIER, run.counters[1].scenarioId)
    }

    @Test
    fun unknown_option_name_is_ignored() = runTest {
        assertEquals(listOf(COUNTER_A, COUNTER_B), run(mapOf("zzz" to 1.0)).counters)
    }

    @Test
    fun non_finite_option_is_ignored() = runTest {
        val run = run(mapOf("a" to Double.NaN, "b" to Double.POSITIVE_INFINITY))

        assertEquals(listOf(COUNTER_A, COUNTER_B), run.counters)
    }

    @Test
    fun last_value_used_when_no_option() = runTest {
        coEvery { mockExtensions.getMenuItems(SCENARIO_ID) } returns
                listOf(menu("a", 3.0), menu("zzz", 4.0), menu("b", Double.NaN))

        assertEquals(listOf(COUNTER_A.copy(defaultValue = 3.0), COUNTER_B), run().counters)
    }

    @Test
    fun menu_read_failure_falls_back_to_defaults() = runTest {
        coEvery { mockExtensions.getMenuItems(SCENARIO_ID) } throws IllegalStateException("db")

        assertEquals(listOf(COUNTER_A, COUNTER_B), run().counters)
    }

    @Test
    fun includes_read_failure_starts_host_alone() = runTest {
        coEvery { mockExtensions.getIncludes(SCENARIO_ID) } throws IllegalStateException("db")

        val run = run()

        assertEquals(hostScreen, run.screenEvents)
        assertTrue(run.modules.isEmpty())
    }

    @Test
    fun option_beats_last_value() = runTest {
        coEvery { mockExtensions.getMenuItems(SCENARIO_ID) } returns listOf(menu("a", 3.0))

        assertEquals(7.0, run(mapOf("a" to 7.0)).counters[0].defaultValue, 0.0)
    }

    @Test
    fun module_events_and_counters_are_merged_after_host() = runTest {
        val moduleCounter = Counter("m1", 2.0, MODULE_IDENTIFIER)
        setupModule(MODULE_ID, MODULE_IDENTIFIER, name = "Mod", counters = listOf(moduleCounter))
        coEvery { mockExtensions.getIncludes(SCENARIO_ID) } returns listOf(include(MODULE_ID))

        val run = run()

        assertEquals(listOf(10L, 11L, 200L, 201L), run.screenEvents.map { it.id.databaseId })
        assertEquals(listOf(12L, 250L), run.triggerEvents.map { it.id.databaseId })
        assertEquals(listOf(COUNTER_A, COUNTER_B, moduleCounter), run.counters)
        assertEquals(1, run.modules.size)
        val module = run.modules[0]
        assertEquals(MODULE_ID, module.scenarioId)
        assertEquals("Mod", module.name)
        assertEquals(setOf(200L, 201L, 250L), module.eventIds)
        assertEquals(TEST_SCENARIO, run.scenario)
    }

    @Test
    fun host_counter_wins_name_clash() = runTest {
        setupModule(MODULE_ID, MODULE_IDENTIFIER, counters = listOf(Counter("b", 99.0, MODULE_IDENTIFIER)))
        coEvery { mockExtensions.getIncludes(SCENARIO_ID) } returns listOf(include(MODULE_ID))

        val run = run(mapOf("b" to 8.0))

        assertEquals(listOf(COUNTER_A, COUNTER_B.copy(defaultValue = 8.0)), run.counters)
    }

    @Test
    fun module_with_call_counter_starts_disabled_and_records_entry_events() = runTest {
        setupModule(MODULE_ID, MODULE_IDENTIFIER, screenEnabled = listOf(true, false, true))
        coEvery { mockExtensions.getIncludes(SCENARIO_ID) } returns listOf(include(MODULE_ID, call = "call"))

        val run = run()

        val moduleScreen = run.screenEvents.filter { it.scenarioId == MODULE_IDENTIFIER }
        assertEquals(3, moduleScreen.size)
        assertTrue(moduleScreen.none { it.enabledOnStart })
        assertTrue(run.triggerEvents.filter { it.scenarioId == MODULE_IDENTIFIER }.none { it.enabledOnStart })
        assertEquals(setOf(200L, 202L, 250L), run.modules[0].entryEventIds)
        assertEquals("call", run.modules[0].callCounter)
    }

    @Test
    fun module_without_call_counter_keeps_flags() = runTest {
        setupModule(MODULE_ID, MODULE_IDENTIFIER, screenEnabled = listOf(true, false))
        coEvery { mockExtensions.getIncludes(SCENARIO_ID) } returns listOf(include(MODULE_ID))

        val run = run()

        assertEquals(listOf(true, true, true, false), run.screenEvents.map { it.enabledOnStart })
        assertTrue(run.triggerEvents.last().enabledOnStart)
        assertTrue(run.modules[0].entryEventIds.isEmpty())
    }

    @Test
    fun load_when_mismatch_skips_module() = runTest {
        setupModule(MODULE_ID, MODULE_IDENTIFIER)
        coEvery { mockExtensions.getIncludes(SCENARIO_ID) } returns
                listOf(include(MODULE_ID, whenCounter = "b", whenValue = 1.0))

        val run = run()

        assertTrue(run.modules.isEmpty())
        assertEquals(hostScreen, run.screenEvents)
    }

    @Test
    fun load_when_match_loads_module() = runTest {
        setupModule(MODULE_ID, MODULE_IDENTIFIER)
        coEvery { mockExtensions.getIncludes(SCENARIO_ID) } returns
                listOf(include(MODULE_ID, whenCounter = "b", whenValue = 1.0))

        assertEquals(1, run(mapOf("b" to 1.0)).modules.size)
        // Default value 5.0 does not match
        assertTrue(run().modules.isEmpty())
    }

    @Test
    fun unresolved_include_gives_missing_modules() = runTest {
        setupModule(MODULE2_ID, MODULE2_IDENTIFIER)
        coEvery { mockRepository.getScenario(MODULE_ID) } returns null
        coEvery { mockExtensions.getIncludes(SCENARIO_ID) } returns listOf(
            include(null, name = "Unlinked", position = 0),
            include(MODULE_ID, name = "Deleted", position = 1),
            include(MODULE2_ID, name = "Fine", position = 2),
        )

        assertEquals(AssemblyResult.MissingModules(listOf("Unlinked", "Deleted")), assembler.assemble(SCENARIO_ID))
    }

    @Test
    fun skipped_unresolved_include_does_not_block() = runTest {
        coEvery { mockExtensions.getIncludes(SCENARIO_ID) } returns
                listOf(include(null, whenCounter = "b", whenValue = 1.0))

        assertTrue(run().modules.isEmpty())
    }

    @Test
    fun self_include_is_skipped() = runTest {
        coEvery { mockExtensions.getIncludes(SCENARIO_ID) } returns listOf(include(SCENARIO_ID))

        val run = run()

        assertTrue(run.modules.isEmpty())
        assertEquals(hostScreen, run.screenEvents)
    }

    @Test
    fun duplicate_include_loaded_once() = runTest {
        setupModule(MODULE_ID, MODULE_IDENTIFIER)
        coEvery { mockExtensions.getIncludes(SCENARIO_ID) } returns
                listOf(include(MODULE_ID, position = 0), include(MODULE_ID, position = 1))

        val run = run()

        assertEquals(1, run.modules.size)
        assertEquals(4, run.screenEvents.size)
    }

    @Test
    fun merged_priorities_strictly_increase() = runTest {
        setupModule(MODULE_ID, MODULE_IDENTIFIER, screenEnabled = listOf(true, true))
        setupModule(MODULE2_ID, MODULE2_IDENTIFIER, screenEnabled = listOf(true, true))
        coEvery { mockExtensions.getIncludes(SCENARIO_ID) } returns
                listOf(include(MODULE_ID, position = 0), include(MODULE2_ID, name = "m2", position = 1))

        val run = run()

        assertEquals(listOf(10L, 11L, 200L, 201L, 300L, 301L), run.screenEvents.map { it.id.databaseId })
        val priorities = run.screenEvents.map { it.priority }
        assertTrue(priorities.zipWithNext().all { (a, b) -> a < b })
    }

    @Test
    fun option_value_can_set_module_counter() = runTest {
        setupModule(MODULE_ID, MODULE_IDENTIFIER, counters = listOf(Counter("m1", 2.0, MODULE_IDENTIFIER)))
        coEvery { mockExtensions.getIncludes(SCENARIO_ID) } returns listOf(include(MODULE_ID))

        val run = run(mapOf("m1" to 6.0))

        assertEquals(6.0, run.counters.single { it.counterName == "m1" }.defaultValue, 0.0)
    }
}
