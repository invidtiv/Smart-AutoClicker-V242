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
package com.buzbuz.smartautoclicker.feature.smart.config.ui.counter.selection

import android.content.Context
import android.os.Build

import androidx.test.core.app.ApplicationProvider

import com.buzbuz.smartautoclicker.core.base.identifier.Identifier
import com.buzbuz.smartautoclicker.core.domain.IRepository
import com.buzbuz.smartautoclicker.core.domain.ScenarioExtensionsRepository
import com.buzbuz.smartautoclicker.core.domain.model.counter.Counter
import com.buzbuz.smartautoclicker.core.domain.model.extensions.ScenarioInclude
import com.buzbuz.smartautoclicker.core.domain.model.scenario.Scenario
import com.buzbuz.smartautoclicker.feature.smart.config.domain.EditionRepository
import com.buzbuz.smartautoclicker.feature.smart.config.domain.model.EditedElementState
import com.buzbuz.smartautoclicker.feature.smart.config.domain.usecase.counter.GetModuleCountersUseCase

import io.mockk.every
import io.mockk.mockk

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain

import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [Build.VERSION_CODES.Q])
class CounterSelectionViewModelTest {

    private val testDispatcher = UnconfinedTestDispatcher()
    private val context: Context = ApplicationProvider.getApplicationContext()

    private val host = Scenario(id = Identifier(databaseId = HOST_ID), name = "Host", detectionQuality = 600)

    private val mockEditionRepository: EditionRepository = mockk(relaxed = true) {
        every { editionState.scenarioState } returns
                flowOf(EditedElementState(value = host, hasChanged = false, canBeSaved = true))
        every { editionState.allEditedCountersFlow } returns
                flowOf(listOf(counter("shared", HOST_ID), counter("hostOnly", HOST_ID)))
    }
    private val mockRepository: IRepository = mockk(relaxed = true) {
        every { getCountersFlow(MODULE_A_ID) } returns flowOf(listOf(counter("callA", MODULE_A_ID), counter("shared", MODULE_A_ID)))
        every { getCountersFlow(MODULE_B_ID) } returns flowOf(listOf(counter("callB", MODULE_B_ID), counter("callA", MODULE_B_ID)))
    }
    private val mockExtensionsRepository: ScenarioExtensionsRepository = mockk(relaxed = true) {
        every { getIncludesFlow(HOST_ID) } returns flowOf(
            listOf(
                ScenarioInclude(hostScenarioId = HOST_ID, moduleScenarioId = MODULE_A_ID, moduleName = "Module A", position = 0),
                ScenarioInclude(hostScenarioId = HOST_ID, moduleScenarioId = null, moduleName = "Missing", position = 1),
                ScenarioInclude(hostScenarioId = HOST_ID, moduleScenarioId = MODULE_B_ID, moduleName = "Module B", position = 2),
            )
        )
    }

    @Before
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    private fun createViewModel() = CounterSelectionViewModel(
        context = context,
        editionRepository = mockEditionRepository,
        monitoredViewsManager = mockk(relaxed = true),
        getModuleCountersUseCase = GetModuleCountersUseCase(mockEditionRepository, mockRepository, mockExtensionsRepository),
    )

    @Test
    fun module_counters_are_listed_with_module_name_and_host_wins_clashes() = runTest(testDispatcher) {
        val viewModel = createViewModel()
        viewModel.setShowModuleCounters(true)

        val items = viewModel.counterNames.first()

        // Host counters first, then module counters; "shared" only once (host), "callA" only once (first module)
        assertEquals(listOf("hostOnly", "shared", "callA", "callB"), items.map { it.counterName })
        assertEquals(
            listOf("hostOnly", "shared", "callA (Module A)", "callB (Module B)"),
            items.map { it.displayName },
        )
    }

    @Test
    fun module_counters_are_not_listed_by_default() = runTest(testDispatcher) {
        val viewModel = createViewModel()

        val items = viewModel.counterNames.first()

        assertEquals(listOf("hostOnly", "shared"), items.map { it.counterName })
        assertEquals(listOf("hostOnly", "shared"), items.map { it.displayName })
    }
}

private fun counter(name: String, scenarioId: Long) =
    Counter(counterName = name, defaultValue = 0.0, scenarioId = Identifier(databaseId = scenarioId))

private const val HOST_ID = 1L
private const val MODULE_A_ID = 2L
private const val MODULE_B_ID = 3L
