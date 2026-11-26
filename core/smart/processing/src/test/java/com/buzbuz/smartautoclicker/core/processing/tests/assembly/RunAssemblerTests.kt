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
import com.buzbuz.smartautoclicker.core.domain.model.counter.Counter
import com.buzbuz.smartautoclicker.core.domain.model.event.ScreenEvent
import com.buzbuz.smartautoclicker.core.domain.model.event.TriggerEvent
import com.buzbuz.smartautoclicker.core.domain.model.scenario.Scenario
import com.buzbuz.smartautoclicker.core.processing.data.assembly.RunAssembler

import io.mockk.coEvery
import io.mockk.mockk

import kotlinx.coroutines.test.runTest

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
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
        private val SCENARIO_IDENTIFIER = Identifier(databaseId = SCENARIO_ID)
        private val TEST_SCENARIO = Scenario(id = SCENARIO_IDENTIFIER, name = "Test", detectionQuality = 960)
        private val COUNTER_A = Counter("a", 0.0, SCENARIO_IDENTIFIER)
        private val COUNTER_B = Counter("b", 5.0, SCENARIO_IDENTIFIER)
    }

    private val screenEvents = listOf(mockk<ScreenEvent>())
    private val triggerEvents = listOf(mockk<TriggerEvent>())
    private val mockRepository: IRepository = mockk()

    private lateinit var assembler: RunAssembler

    @Before
    fun setUp() {
        coEvery { mockRepository.getScenario(SCENARIO_ID) } returns TEST_SCENARIO
        coEvery { mockRepository.getScreenEvents(SCENARIO_ID) } returns screenEvents
        coEvery { mockRepository.getTriggerEvents(SCENARIO_ID) } returns triggerEvents
        coEvery { mockRepository.getCounters(SCENARIO_ID) } returns listOf(COUNTER_A, COUNTER_B)
        assembler = RunAssembler(mockRepository)
    }

    @Test
    fun unknown_scenario_returns_null() = runTest {
        coEvery { mockRepository.getScenario(SCENARIO_ID) } returns null

        assertNull(assembler.assemble(SCENARIO_ID))
    }

    @Test
    fun no_options_returns_repository_data_as_is() = runTest {
        val run = assembler.assemble(SCENARIO_ID)

        assertNotNull(run)
        assertEquals(TEST_SCENARIO, run!!.scenario)
        assertEquals(screenEvents, run.screenEvents)
        assertEquals(triggerEvents, run.triggerEvents)
        assertEquals(listOf(COUNTER_A, COUNTER_B), run.counters)
    }

    @Test
    fun option_overrides_matching_counter_start() = runTest {
        val run = assembler.assemble(SCENARIO_ID, mapOf("b" to 9.0))!!

        assertEquals(listOf(COUNTER_A, COUNTER_B.copy(defaultValue = 9.0)), run.counters)
        assertEquals(listOf("a", "b"), run.counters.map { it.counterName })
        assertEquals(0.0, run.counters[0].defaultValue, 0.0)
        assertEquals(9.0, run.counters[1].defaultValue, 0.0)
        assertEquals(SCENARIO_IDENTIFIER, run.counters[1].scenarioId)
    }

    @Test
    fun unknown_option_name_is_ignored() = runTest {
        val run = assembler.assemble(SCENARIO_ID, mapOf("zzz" to 1.0))!!

        assertEquals(2, run.counters.size)
        assertEquals(listOf(COUNTER_A, COUNTER_B), run.counters)
    }

    @Test
    fun non_finite_option_is_ignored() = runTest {
        val run = assembler.assemble(
            SCENARIO_ID,
            mapOf("a" to Double.NaN, "b" to Double.POSITIVE_INFINITY),
        )!!

        assertEquals(0.0, run.counters[0].defaultValue, 0.0)
        assertEquals(5.0, run.counters[1].defaultValue, 0.0)
    }
}
