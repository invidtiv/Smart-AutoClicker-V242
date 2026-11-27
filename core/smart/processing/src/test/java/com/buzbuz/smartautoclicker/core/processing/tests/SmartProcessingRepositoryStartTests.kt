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
package com.buzbuz.smartautoclicker.core.processing.tests

import android.content.Context
import android.os.Build

import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4

import com.buzbuz.smartautoclicker.core.base.identifier.Identifier
import com.buzbuz.smartautoclicker.core.domain.IRepository
import com.buzbuz.smartautoclicker.core.domain.ScenarioExtensionsRepository
import com.buzbuz.smartautoclicker.core.domain.model.counter.Counter
import com.buzbuz.smartautoclicker.core.domain.model.event.ScreenEvent
import com.buzbuz.smartautoclicker.core.domain.model.event.TriggerEvent
import com.buzbuz.smartautoclicker.core.domain.model.extensions.ScenarioInclude
import com.buzbuz.smartautoclicker.core.domain.model.scenario.Scenario
import com.buzbuz.smartautoclicker.core.processing.data.DetectorEngine
import com.buzbuz.smartautoclicker.core.processing.data.DetectorState
import com.buzbuz.smartautoclicker.core.processing.data.assembly.RunAssembler
import com.buzbuz.smartautoclicker.core.processing.domain.SmartProcessingRepositoryImpl
import com.buzbuz.smartautoclicker.core.processing.domain.StartResult

import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify

import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/** Tests for the start path of [SmartProcessingRepositoryImpl]. */
@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(AndroidJUnit4::class)
@Config(sdk = [Build.VERSION_CODES.Q])
class SmartProcessingRepositoryStartTests {

    private companion object {
        private const val SCENARIO_ID = 1L
        private val SCENARIO_IDENTIFIER = Identifier(databaseId = SCENARIO_ID)
        private val TEST_SCENARIO = Scenario(id = SCENARIO_IDENTIFIER, name = "Test", detectionQuality = 960)
        private val COUNTER_A = Counter("a", 0.0, SCENARIO_IDENTIFIER)
        private val COUNTER_B = Counter("b", 5.0, SCENARIO_IDENTIFIER)
    }

    private val context: Context = ApplicationProvider.getApplicationContext()
    private val screenEvents = listOf(mockk<ScreenEvent>())
    private val triggerEvents = listOf(mockk<TriggerEvent>())
    private val mockRepository: IRepository = mockk(relaxed = true)
    private val mockEngine: DetectorEngine = mockk(relaxed = true)
    private val mockExtensions: ScenarioExtensionsRepository = mockk()

    private lateinit var repository: SmartProcessingRepositoryImpl

    @Before
    fun setUp() {
        coEvery { mockRepository.getScenario(SCENARIO_ID) } returns TEST_SCENARIO
        coEvery { mockRepository.getScreenEvents(SCENARIO_ID) } returns screenEvents
        coEvery { mockRepository.getTriggerEvents(SCENARIO_ID) } returns triggerEvents
        coEvery { mockRepository.getCounters(SCENARIO_ID) } returns listOf(COUNTER_A, COUNTER_B)
        coEvery { mockExtensions.getIncludes(SCENARIO_ID) } returns emptyList()
        coEvery { mockExtensions.getMenuItems(SCENARIO_ID) } returns emptyList()
        every { mockExtensions.getIncludesFlow(SCENARIO_ID) } returns flowOf(emptyList())
        every { mockRepository.getEventsFlow(SCENARIO_ID) } returns flowOf(emptyList())
        every { mockEngine.state } returns MutableStateFlow(DetectorState.RECORDING)

        val dispatcher = UnconfinedTestDispatcher()
        repository = SmartProcessingRepositoryImpl(
            context = context,
            mainDispatcher = dispatcher,
            ioDispatcher = dispatcher,
            scenarioRepository = mockRepository,
            extensionsRepository = mockExtensions,
            runAssembler = RunAssembler(mockRepository, mockExtensions),
            detectorEngine = mockEngine,
        )
        repository.setScenarioId(SCENARIO_IDENTIFIER)
    }

    @Test
    fun start_passes_overridden_counters_to_engine() = runTest {
        repository.startDetection(context, false, false, null, mapOf("b" to 9.0))

        coVerify {
            mockEngine.startDetection(
                context = any(),
                scenario = any(),
                screenEvents = any(),
                triggerEvents = any(),
                counters = match { counters ->
                    counters.single { it.counterName == "b" }.defaultValue == 9.0 &&
                            counters.single { it.counterName == "a" }.defaultValue == 0.0
                },
                liveDebugging = any(),
                generateReport = any(),
                imageDetectorFactory = any(),
            )
        }
    }

    @Test
    fun start_without_options_passes_repository_counters() = runTest {
        repository.startDetection(context, false, false, null)

        coVerify {
            mockEngine.startDetection(
                context = any(),
                scenario = TEST_SCENARIO,
                screenEvents = screenEvents,
                triggerEvents = triggerEvents,
                counters = listOf(COUNTER_A, COUNTER_B),
                liveDebugging = false,
                generateReport = false,
                imageDetectorFactory = any(),
            )
        }
    }

    @Test
    fun start_passes_loaded_modules_to_engine() = runTest {
        val moduleId = 2L
        coEvery { mockExtensions.getIncludes(SCENARIO_ID) } returns listOf(
            ScenarioInclude(
                hostScenarioId = SCENARIO_ID, moduleScenarioId = moduleId, moduleName = "M", position = 0,
                callCounter = "a",
            ),
        )
        coEvery { mockRepository.getScenario(moduleId) } returns
                Scenario(id = Identifier(databaseId = moduleId), name = "M", detectionQuality = 960)
        coEvery { mockRepository.getScreenEvents(moduleId) } returns emptyList()
        coEvery { mockRepository.getTriggerEvents(moduleId) } returns emptyList()
        coEvery { mockRepository.getCounters(moduleId) } returns emptyList()

        repository.startDetection(context, false, false, null)

        coVerify {
            mockEngine.startDetection(
                context = any(),
                scenario = any(),
                screenEvents = any(),
                triggerEvents = any(),
                counters = any(),
                liveDebugging = any(),
                generateReport = any(),
                modules = match { modules -> modules.single().scenarioId == moduleId && modules.single().callCounter == "a" },
                imageDetectorFactory = any(),
            )
        }
    }

    @Test
    fun start_returns_started() = runTest {
        assertEquals(StartResult.Started, repository.startDetection(context, false, false, null))
    }

    @Test
    fun missing_module_returns_result_and_does_not_start_engine() = runTest {
        coEvery { mockExtensions.getIncludes(SCENARIO_ID) } returns listOf(
            ScenarioInclude(hostScenarioId = SCENARIO_ID, moduleScenarioId = null, moduleName = "Gone", position = 0),
        )

        val result = repository.startDetection(context, false, false, null)

        assertEquals(StartResult.MissingModules(listOf("Gone")), result)
        verify(exactly = 0) {
            mockEngine.startDetection(any(), any(), any(), any(), any(), any(), any(), any(), any())
        }
    }

    @Test
    fun can_start_with_only_includes() = runTest {
        every { mockExtensions.getIncludesFlow(SCENARIO_ID) } returns flowOf(listOf(
            ScenarioInclude(hostScenarioId = SCENARIO_ID, moduleScenarioId = 2L, moduleName = "M", position = 0),
        ))

        assertTrue(repository.canStartDetection.first())
    }

    @Test
    fun can_start_survives_includes_flow_failure() = runTest {
        every { mockExtensions.getIncludesFlow(SCENARIO_ID) } returns flow { throw IllegalStateException("db") }
        every { mockRepository.getEventsFlow(SCENARIO_ID) } returns flowOf(listOf(
            ScreenEvent(
                id = Identifier(databaseId = 10), scenarioId = SCENARIO_IDENTIFIER, name = "e", conditionOperator = 1,
                enabledOnStart = true, priority = 0, keepDetecting = false, cooldownMs = 0,
            ),
        ))

        assertTrue(repository.canStartDetection.first())
    }

    @Test
    fun cannot_start_without_enabled_event_or_include() = runTest {
        assertFalse(repository.canStartDetection.first())
    }

    @Test
    fun start_with_unknown_scenario_does_not_call_engine() = runTest {
        coEvery { mockRepository.getScenario(SCENARIO_ID) } returns null

        assertEquals(StartResult.ScenarioNotFound, repository.startDetection(context, false, false, null))

        verify(exactly = 0) {
            mockEngine.startDetection(any(), any(), any(), any(), any(), any(), any(), any(), any())
        }
    }
}
