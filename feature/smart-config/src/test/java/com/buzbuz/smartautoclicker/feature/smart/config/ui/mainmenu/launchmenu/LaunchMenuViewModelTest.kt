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
package com.buzbuz.smartautoclicker.feature.smart.config.ui.mainmenu.launchmenu

import android.os.Build

import com.buzbuz.smartautoclicker.core.base.identifier.Identifier
import com.buzbuz.smartautoclicker.core.domain.IRepository
import com.buzbuz.smartautoclicker.core.domain.ScenarioExtensionsRepository
import com.buzbuz.smartautoclicker.core.domain.model.counter.Counter
import com.buzbuz.smartautoclicker.core.domain.model.extensions.MenuItem
import com.buzbuz.smartautoclicker.core.domain.model.extensions.MenuItemType
import com.buzbuz.smartautoclicker.core.domain.model.extensions.MenuOption
import com.buzbuz.smartautoclicker.core.domain.model.scenario.Scenario
import com.buzbuz.smartautoclicker.core.processing.domain.SmartProcessingRepository

import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain

import org.junit.After
import org.junit.Assert.assertEquals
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
class LaunchMenuViewModelTest {

    private val testDispatcher = UnconfinedTestDispatcher()

    private val mockSmartProcessingRepository: SmartProcessingRepository = mockk(relaxed = true) {
        every { scenarioId } returns MutableStateFlow(Identifier(databaseId = SCENARIO_ID))
    }
    private val mockRepository: IRepository = mockk(relaxed = true) {
        coEvery { getScenario(SCENARIO_ID) } returns Scenario(
            id = Identifier(databaseId = SCENARIO_ID),
            name = SCENARIO_NAME,
            detectionQuality = 600,
        )
    }
    private val mockExtensionsRepository: ScenarioExtensionsRepository = mockk(relaxed = true)

    @Before
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    private fun givenMenu(counters: List<Counter>, items: List<MenuItem>) {
        coEvery { mockRepository.getCounters(SCENARIO_ID) } returns counters
        coEvery { mockExtensionsRepository.getMenuItems(SCENARIO_ID) } returns items
    }

    private fun createViewModel() =
        LaunchMenuViewModel(mockSmartProcessingRepository, mockRepository, mockExtensionsRepository)

    private fun LaunchMenuViewModel.items(): List<LaunchMenuItemUi> =
        uiState.value!!.items

    @Test
    fun prefills_last_value_then_default() {
        givenMenu(
            counters = listOf(counter("a", 1.0), counter("b", 3.0), counter("s", 0.0)),
            items = listOf(
                numberItem("a", lastValue = 5.0),
                numberItem("b", lastValue = null),
                MenuItem(SCENARIO_ID, "s", 2, "S", MenuItemType.SWITCH, lastValue = 1.0),
            ),
        )

        val items = createViewModel().items()

        assertEquals(SCENARIO_NAME, createViewModel().uiState.value!!.scenarioName)
        assertEquals("5", (items[0] as LaunchMenuItemUi.Number).text)
        assertEquals("3", (items[1] as LaunchMenuItemUi.Number).text)
        assertTrue((items[2] as LaunchMenuItemUi.Switch).isChecked)
    }

    @Test
    fun choice_falls_back_to_first_option() {
        givenMenu(
            counters = listOf(counter("c", 9.0), counter("d", 2.0)),
            items = listOf(
                choiceItem("c", lastValue = 7.0),
                choiceItem("d", lastValue = null),
            ),
        )

        val items = createViewModel().items()

        assertEquals(0, (items[0] as LaunchMenuItemUi.Choice).selectedIndex)
        assertEquals(1, (items[1] as LaunchMenuItemUi.Choice).selectedIndex)
        assertEquals(listOf("One", "Two"), (items[0] as LaunchMenuItemUi.Choice).optionLabels)
    }

    @Test
    fun number_out_of_range_blocks_start() = runTest(testDispatcher) {
        givenMenu(
            counters = listOf(counter("n", 1.0)),
            items = listOf(numberItem("n", min = 1.0, max = 10.0)),
        )
        val viewModel = createViewModel()

        viewModel.setNumber("n", "11")

        assertNull(viewModel.start())
        assertEquals(NumberError.OUT_OF_RANGE, (viewModel.items()[0] as LaunchMenuItemUi.Number).error)
        coVerify(exactly = 0) { mockExtensionsRepository.rememberAnswers(any(), any()) }

        viewModel.setNumber("n", "10")
        assertEquals(mapOf("n" to 10.0), viewModel.start())
    }

    @Test
    fun empty_number_blocks_start() = runTest(testDispatcher) {
        givenMenu(
            counters = listOf(counter("n", 1.0)),
            items = listOf(numberItem("n")),
        )
        val viewModel = createViewModel()

        viewModel.setNumber("n", "")

        assertNull(viewModel.start())
        assertEquals(NumberError.EMPTY, (viewModel.items()[0] as LaunchMenuItemUi.Number).error)

        viewModel.setNumber("n", "Infinity")
        assertNull(viewModel.start())
        assertEquals(NumberError.INVALID, (viewModel.items()[0] as LaunchMenuItemUi.Number).error)
        coVerify(exactly = 0) { mockExtensionsRepository.rememberAnswers(any(), any()) }
    }

    @Test
    fun start_remembers_answers_and_returns_values() = runTest(testDispatcher) {
        givenMenu(
            counters = listOf(counter("s", 0.0), counter("c", 1.0), counter("n", 0.0)),
            items = listOf(
                MenuItem(SCENARIO_ID, "s", 0, "S", MenuItemType.SWITCH),
                choiceItem("c"),
                numberItem("n"),
            ),
        )
        val viewModel = createViewModel()

        viewModel.setSwitch("s", true)
        viewModel.setChoice("c", 1)
        viewModel.setNumber("n", "4.5")
        val values = viewModel.start()

        val expected = mapOf("s" to 1.0, "c" to 2.0, "n" to 4.5)
        assertEquals(expected, values)
        coVerify(exactly = 1) { mockExtensionsRepository.rememberAnswers(SCENARIO_ID, expected) }
    }

    @Test
    fun items_for_deleted_counters_are_hidden() = runTest(testDispatcher) {
        givenMenu(
            counters = listOf(counter("kept", 2.0)),
            items = listOf(
                numberItem("deleted", lastValue = 1.0),
                numberItem("kept"),
                MenuItem(SCENARIO_ID, "kept", 2, "No options", MenuItemType.CHOICE),
            ),
        )
        val viewModel = createViewModel()

        val items = viewModel.items()
        assertEquals(1, items.size)
        assertEquals("kept", items[0].counterName)
        assertEquals(mapOf("kept" to 2.0), viewModel.start())
    }

    private fun counter(name: String, default: Double) =
        Counter(counterName = name, defaultValue = default, scenarioId = Identifier(databaseId = SCENARIO_ID))

    private fun numberItem(name: String, lastValue: Double? = null, min: Double? = null, max: Double? = null) =
        MenuItem(SCENARIO_ID, name, 0, "Label $name", MenuItemType.NUMBER, min = min, max = max, lastValue = lastValue)

    private fun choiceItem(name: String, lastValue: Double? = null) =
        MenuItem(
            scenarioId = SCENARIO_ID,
            counterName = name,
            position = 0,
            label = "Label $name",
            type = MenuItemType.CHOICE,
            options = listOf(MenuOption("One", 1.0), MenuOption("Two", 2.0)),
            lastValue = lastValue,
        )
}

private const val SCENARIO_ID = 42L
private const val SCENARIO_NAME = "My script"
