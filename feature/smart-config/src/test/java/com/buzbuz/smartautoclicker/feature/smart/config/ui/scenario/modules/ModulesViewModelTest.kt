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
package com.buzbuz.smartautoclicker.feature.smart.config.ui.scenario.modules

import android.os.Build

import com.buzbuz.smartautoclicker.core.base.identifier.Identifier
import com.buzbuz.smartautoclicker.core.domain.IRepository
import com.buzbuz.smartautoclicker.core.domain.ScenarioExtensionsRepository
import com.buzbuz.smartautoclicker.core.domain.model.counter.Counter
import com.buzbuz.smartautoclicker.core.domain.model.extensions.ScenarioInclude
import com.buzbuz.smartautoclicker.core.domain.model.scenario.Scenario
import com.buzbuz.smartautoclicker.feature.smart.config.domain.EditionRepository

import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import io.mockk.slot

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain

import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [Build.VERSION_CODES.Q])
class ModulesViewModelTest {

    private val testDispatcher = UnconfinedTestDispatcher()

    private val host = scenario(HOST_ID, "Host")
    private val moduleA = scenario(MODULE_A_ID, "Module A")
    private val moduleB = scenario(MODULE_B_ID, "Module B")
    private val moduleC = scenario(MODULE_C_ID, "Module C")

    private val scenariosFlow = MutableStateFlow(listOf(host, moduleA, moduleB, moduleC))
    private val includesFlow = MutableStateFlow<List<ScenarioInclude>>(emptyList())

    private val mockEditionRepository: EditionRepository = mockk(relaxed = true) {
        every { editionState.getScenario() } returns host
    }
    private val mockRepository: IRepository = mockk(relaxed = true) {
        every { scenarios } returns scenariosFlow
        coEvery { getScenario(any<Long>()) } answers {
            scenariosFlow.value.find { it.id.databaseId == firstArg<Long>() }
        }
    }
    private val mockExtensionsRepository: ScenarioExtensionsRepository = mockk(relaxed = true) {
        every { getIncludesFlow(HOST_ID) } returns includesFlow
        coEvery { getIncludes(HOST_ID) } answers { includesFlow.value }
    }

    @Before
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    private fun createModulesViewModel() =
        ModulesViewModel(mockEditionRepository, mockRepository, mockExtensionsRepository)

    private fun createConfigViewModel(
        moduleId: Long,
        moduleCounters: List<String>,
        hostCounters: List<String>,
    ): ModuleConfigViewModel {
        coEvery { mockRepository.getCounters(moduleId) } returns moduleCounters.map { counter(it, moduleId) }
        coEvery { mockRepository.getCounters(HOST_ID) } returns hostCounters.map { counter(it, HOST_ID) }
        return ModuleConfigViewModel(mockEditionRepository, mockRepository, mockExtensionsRepository).apply {
            setModule(moduleId)
        }
    }

    @Test
    fun candidates_exclude_host_and_already_included() = runTest(testDispatcher) {
        includesFlow.value = listOf(include(MODULE_B_ID, "Module B", position = 0))
        val viewModel = createModulesViewModel()

        val candidates = viewModel.uiState.value!!.candidates
        assertEquals(listOf(MODULE_A_ID, MODULE_C_ID), candidates.map { it.scenarioId })
        assertEquals(listOf("Module A", "Module C"), candidates.map { it.name })
    }

    @Test
    fun add_appends_with_next_position() = runTest(testDispatcher) {
        val first = include(MODULE_A_ID, "Module A", position = 0, callCounter = "callA", pauseHost = false)
        val second = include(null, "Gone", position = 1)
        includesFlow.value = listOf(first, second)
        val viewModel = createModulesViewModel()

        viewModel.addModule(MODULE_C_ID)

        val written = slot<List<ScenarioInclude>>()
        coVerify(exactly = 1) { mockExtensionsRepository.setIncludes(HOST_ID, capture(written)) }
        assertEquals(3, written.captured.size)
        assertEquals(first, written.captured[0])
        assertEquals(second, written.captured[1])
        written.captured[2].let { added ->
            assertEquals(HOST_ID, added.hostScenarioId)
            assertEquals(MODULE_C_ID, added.moduleScenarioId)
            assertEquals("Module C", added.moduleName)
            assertEquals(2, added.position)
            assertNull(added.callCounter)
            assertTrue(added.pauseHost)
            assertNull(added.loadWhenCounter)
            assertNull(added.loadWhenValue)
        }
    }

    @Test
    fun add_ignores_host_and_already_included() = runTest(testDispatcher) {
        includesFlow.value = listOf(include(MODULE_A_ID, "Module A", position = 0))
        val viewModel = createModulesViewModel()

        viewModel.addModule(HOST_ID)
        viewModel.addModule(MODULE_A_ID)

        coVerify(exactly = 0) { mockExtensionsRepository.setIncludes(any(), any()) }
    }

    @Test
    fun remove_and_reorder_renumber_positions() = runTest(testDispatcher) {
        val a = include(MODULE_A_ID, "Module A", position = 0)
        val b = include(MODULE_B_ID, "Module B", position = 1)
        val c = include(MODULE_C_ID, "Module C", position = 2)
        includesFlow.value = listOf(a, b, c)
        coEvery { mockExtensionsRepository.setIncludes(HOST_ID, any()) } answers { includesFlow.value = secondArg() }
        val viewModel = createModulesViewModel()

        viewModel.removeModule(0, MODULE_A_ID, "Module A")
        assertEquals(listOf(b.copy(position = 0), c.copy(position = 1)), includesFlow.value)

        viewModel.moveModuleDown(0, MODULE_B_ID, "Module B")
        assertEquals(listOf(c.copy(position = 0), b.copy(position = 1)), includesFlow.value)

        viewModel.moveModuleUp(1, MODULE_B_ID, "Module B")
        assertEquals(listOf(b.copy(position = 0), c.copy(position = 1)), includesFlow.value)

        val items = viewModel.uiState.value!!.items
        assertEquals(listOf(0, 1), items.map { it.position })
        assertFalse(items[0].canMoveUp)
        assertTrue(items[0].canMoveDown)
        assertTrue(items[1].canMoveUp)
        assertFalse(items[1].canMoveDown)
    }

    @Test
    fun unresolved_include_is_flagged_missing() = runTest(testDispatcher) {
        includesFlow.value = listOf(
            include(MODULE_A_ID, "Module A", position = 0),
            include(null, "Deleted module", position = 1),
        )
        val viewModel = createModulesViewModel()

        val items = viewModel.uiState.value!!.items
        assertFalse(items[0].isMissing)
        assertTrue(items[0].isConfigurable)
        assertEquals("Deleted module", items[1].name)
        assertTrue(items[1].isMissing)
        assertFalse(items[1].isConfigurable)

        // A missing module can still be removed
        viewModel.removeModule(1, null, "Deleted module")
        coVerify(exactly = 1) {
            mockExtensionsRepository.setIncludes(HOST_ID, listOf(include(MODULE_A_ID, "Module A", position = 0)))
        }
    }

    @Test
    fun remove_with_stale_position_does_nothing() = runTest(testDispatcher) {
        includesFlow.value = listOf(
            include(MODULE_B_ID, "Module B", position = 0),
            include(MODULE_C_ID, "Module C", position = 1),
        )
        val viewModel = createModulesViewModel()

        // The user saw Module A at position 0, but the list has changed since
        viewModel.removeModule(0, MODULE_A_ID, "Module A")
        viewModel.moveModuleDown(0, MODULE_A_ID, "Module A")
        viewModel.removeModule(5, MODULE_C_ID, "Module C")

        coVerify(exactly = 0) { mockExtensionsRepository.setIncludes(any(), any()) }
    }

    @Test
    fun unsaved_host_has_no_modules_editor() = runTest(testDispatcher) {
        every { mockEditionRepository.editionState.getScenario() } returns
                Scenario(id = Identifier(databaseId = 0, tempId = 1), name = "New", detectionQuality = 600)
        val viewModel = createModulesViewModel()

        assertFalse(viewModel.uiState.value!!.isAvailable)
        viewModel.addModule(MODULE_A_ID)
        coVerify(exactly = 0) { mockExtensionsRepository.setIncludes(any(), any()) }
    }

    @Test
    fun pause_host_requires_call_counter() = runTest(testDispatcher) {
        includesFlow.value = listOf(include(MODULE_A_ID, "Module A", position = 0))
        val viewModel = createConfigViewModel(MODULE_A_ID, moduleCounters = listOf("callA"), hostCounters = emptyList())

        viewModel.uiState.value!!.let { state ->
            assertNull(state.callCounter)
            assertFalse(state.isPauseHostEnabled)
            assertTrue(state.pauseHost)
            assertEquals(listOf("callA"), state.callCounterNames)
        }

        // Ignored without a call counter
        viewModel.setPauseHost(false)
        assertTrue(viewModel.uiState.value!!.pauseHost)

        viewModel.setCallCounter("callA")
        assertTrue(viewModel.uiState.value!!.isPauseHostEnabled)
        viewModel.setPauseHost(false)
        assertFalse(viewModel.uiState.value!!.pauseHost)
        assertTrue(viewModel.save())

        coVerify(exactly = 1) {
            mockExtensionsRepository.setIncludes(
                HOST_ID,
                listOf(include(MODULE_A_ID, "Module A", position = 0, callCounter = "callA", pauseHost = false)),
            )
        }
    }

    @Test
    fun no_call_counter_stores_pause_host_true() = runTest(testDispatcher) {
        includesFlow.value = listOf(
            include(MODULE_B_ID, "Module B", position = 0),
            include(MODULE_A_ID, "Module A", position = 1, callCounter = "callA", pauseHost = false),
        )
        val viewModel = createConfigViewModel(MODULE_A_ID, moduleCounters = listOf("callA"), hostCounters = emptyList())
        assertFalse(viewModel.uiState.value!!.pauseHost)

        viewModel.setCallCounter(null)
        assertTrue(viewModel.save())

        coVerify(exactly = 1) {
            mockExtensionsRepository.setIncludes(
                HOST_ID,
                listOf(
                    include(MODULE_B_ID, "Module B", position = 0),
                    include(MODULE_A_ID, "Module A", position = 1, callCounter = null, pauseHost = true),
                ),
            )
        }
    }

    @Test
    fun load_when_counter_without_number_blocks_save() = runTest(testDispatcher) {
        includesFlow.value = listOf(include(MODULE_A_ID, "Module A", position = 0))
        val viewModel = createConfigViewModel(MODULE_A_ID, moduleCounters = emptyList(), hostCounters = listOf("mode"))
        assertEquals(listOf("mode"), viewModel.uiState.value!!.loadWhenCounterNames)

        viewModel.setLoadWhenCounter("mode")
        viewModel.uiState.value!!.let { state ->
            assertTrue(state.loadWhenValueError)
            assertFalse(state.canBeSaved)
        }
        assertFalse(viewModel.save())

        viewModel.setLoadWhenValue("abc")
        assertFalse(viewModel.uiState.value!!.canBeSaved)
        assertFalse(viewModel.save())
        coVerify(exactly = 0) { mockExtensionsRepository.setIncludes(any(), any()) }

        viewModel.setLoadWhenValue("2")
        assertTrue(viewModel.uiState.value!!.canBeSaved)
        assertTrue(viewModel.save())
        coVerify(exactly = 1) {
            mockExtensionsRepository.setIncludes(
                HOST_ID,
                listOf(include(MODULE_A_ID, "Module A", position = 0, loadWhenCounter = "mode", loadWhenValue = 2.0)),
            )
        }
    }

    @Test
    fun clearing_load_when_counter_stores_no_value() = runTest(testDispatcher) {
        includesFlow.value = listOf(
            include(MODULE_A_ID, "Module A", position = 0, loadWhenCounter = "mode", loadWhenValue = 3.0),
        )
        val viewModel = createConfigViewModel(MODULE_A_ID, moduleCounters = emptyList(), hostCounters = listOf("mode"))
        assertEquals("3", viewModel.uiState.value!!.loadWhenValueText)

        viewModel.setLoadWhenCounter(null)
        assertTrue(viewModel.save())

        coVerify(exactly = 1) {
            mockExtensionsRepository.setIncludes(HOST_ID, listOf(include(MODULE_A_ID, "Module A", position = 0)))
        }
    }

    private fun include(
        moduleId: Long?,
        name: String,
        position: Int,
        callCounter: String? = null,
        pauseHost: Boolean = true,
        loadWhenCounter: String? = null,
        loadWhenValue: Double? = null,
    ) = ScenarioInclude(
        hostScenarioId = HOST_ID,
        moduleScenarioId = moduleId,
        moduleName = name,
        position = position,
        callCounter = callCounter,
        pauseHost = pauseHost,
        loadWhenCounter = loadWhenCounter,
        loadWhenValue = loadWhenValue,
    )
}

private fun scenario(id: Long, name: String) =
    Scenario(id = Identifier(databaseId = id), name = name, detectionQuality = 600)

private fun counter(name: String, scenarioId: Long) =
    Counter(counterName = name, defaultValue = 0.0, scenarioId = Identifier(databaseId = scenarioId))

private const val HOST_ID = 1L
private const val MODULE_A_ID = 2L
private const val MODULE_B_ID = 3L
private const val MODULE_C_ID = 4L
