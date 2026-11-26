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
package com.buzbuz.smartautoclicker.feature.smart.config.ui.counter.launchoption

import android.os.Build

import com.buzbuz.smartautoclicker.core.base.identifier.Identifier
import com.buzbuz.smartautoclicker.core.domain.IRepository
import com.buzbuz.smartautoclicker.core.domain.ScenarioExtensionsRepository
import com.buzbuz.smartautoclicker.core.domain.model.counter.Counter
import com.buzbuz.smartautoclicker.core.domain.model.extensions.MenuItem
import com.buzbuz.smartautoclicker.core.domain.model.extensions.MenuItemType
import com.buzbuz.smartautoclicker.core.domain.model.extensions.MenuOption
import com.buzbuz.smartautoclicker.core.domain.model.scenario.Scenario
import com.buzbuz.smartautoclicker.feature.smart.config.domain.EditionRepository

import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import io.mockk.slot

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain

import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [Build.VERSION_CODES.Q])
class CounterLaunchOptionViewModelTest {

    private val testDispatcher = UnconfinedTestDispatcher()

    private val mockEditionRepository: EditionRepository = mockk(relaxed = true) {
        every { editionState.getScenario() } returns Scenario(
            id = Identifier(databaseId = SCENARIO_ID),
            name = "Host",
            detectionQuality = 600,
        )
    }
    private val mockRepository: IRepository = mockk(relaxed = true)
    private val mockExtensionsRepository: ScenarioExtensionsRepository = mockk(relaxed = true)

    @Before
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    private fun given(savedCounters: List<String>, items: List<MenuItem>) {
        coEvery { mockRepository.getCounters(SCENARIO_ID) } returns savedCounters.map { name ->
            Counter(counterName = name, defaultValue = 0.0, scenarioId = Identifier(databaseId = SCENARIO_ID))
        }
        coEvery { mockExtensionsRepository.getMenuItems(SCENARIO_ID) } returns items
    }

    private fun createViewModel(counterName: String) =
        CounterLaunchOptionViewModel(mockEditionRepository, mockRepository, mockExtensionsRepository).apply {
            setCounter(counterName)
        }

    @Test
    fun saving_adds_item_last_and_keeps_others() = runTest(testDispatcher) {
        val first = item("first", MenuItemType.SWITCH, position = 0, lastValue = 1.0)
        val second = item("second", MenuItemType.NUMBER, position = 1, min = 0.0, max = 5.0)
        given(savedCounters = listOf("first", "second", "new"), items = listOf(first, second))
        val viewModel = createViewModel("new")

        viewModel.setEnabled(true)
        viewModel.setLabel("New one")
        viewModel.setType(MenuItemType.NUMBER)
        viewModel.setMin("1")
        viewModel.setMax("3")
        assertTrue(viewModel.save())

        val written = slot<List<MenuItem>>()
        coVerify(exactly = 1) { mockExtensionsRepository.setMenuItems(SCENARIO_ID, capture(written)) }
        assertEquals(3, written.captured.size)
        assertEquals(first, written.captured[0])
        assertEquals(second, written.captured[1])
        written.captured[2].let { newItem ->
            assertEquals("new", newItem.counterName)
            assertEquals("New one", newItem.label)
            assertEquals(MenuItemType.NUMBER, newItem.type)
            assertEquals(1.0, newItem.min)
            assertEquals(3.0, newItem.max)
            assertEquals(2, newItem.position)
        }
    }

    @Test
    fun disabling_removes_only_that_item() = runTest(testDispatcher) {
        val first = item("first", MenuItemType.SWITCH, position = 0)
        val target = item("target", MenuItemType.NUMBER, position = 1)
        val last = item("last", MenuItemType.SWITCH, position = 2)
        given(savedCounters = listOf("first", "target", "last"), items = listOf(first, target, last))
        val viewModel = createViewModel("target")
        assertTrue(viewModel.uiState.value!!.isEnabled)

        viewModel.setEnabled(false)
        assertTrue(viewModel.save())

        coVerify(exactly = 1) { mockExtensionsRepository.setMenuItems(SCENARIO_ID, listOf(first, last)) }
    }

    @Test
    fun unsaved_counter_cannot_be_configured() = runTest(testDispatcher) {
        given(savedCounters = listOf("other"), items = emptyList())
        val viewModel = createViewModel("notSavedYet")

        val state = viewModel.uiState.value!!
        assertFalse(state.isConfigurable)
        assertFalse(state.canBeSaved)

        viewModel.setEnabled(true)
        assertFalse(viewModel.save())
        coVerify(exactly = 0) { mockExtensionsRepository.setMenuItems(any(), any()) }
    }

    @Test
    fun choice_requires_at_least_one_option_to_save() = runTest(testDispatcher) {
        given(savedCounters = listOf("c"), items = emptyList())
        val viewModel = createViewModel("c")

        viewModel.setEnabled(true)
        viewModel.setType(MenuItemType.CHOICE)
        assertFalse(viewModel.uiState.value!!.canBeSaved)
        assertFalse(viewModel.save())
        coVerify(exactly = 0) { mockExtensionsRepository.setMenuItems(any(), any()) }

        viewModel.addOption()
        val optionId = viewModel.uiState.value!!.options.single().id
        viewModel.setOptionLabel(optionId, "Easy")
        viewModel.setOptionValue(optionId, "2")
        assertTrue(viewModel.uiState.value!!.canBeSaved)
        assertTrue(viewModel.save())

        val written = slot<List<MenuItem>>()
        coVerify(exactly = 1) { mockExtensionsRepository.setMenuItems(SCENARIO_ID, capture(written)) }
        assertEquals(listOf(MenuOption("Easy", 2.0)), written.captured.single().options)
    }

    private fun item(
        name: String,
        type: MenuItemType,
        position: Int,
        min: Double? = null,
        max: Double? = null,
        lastValue: Double? = null,
    ) = MenuItem(SCENARIO_ID, name, position, "Label $name", type, min = min, max = max, lastValue = lastValue)
}

private const val SCENARIO_ID = 7L
