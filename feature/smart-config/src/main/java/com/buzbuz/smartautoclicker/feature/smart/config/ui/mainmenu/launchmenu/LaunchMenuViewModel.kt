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

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope

import com.buzbuz.smartautoclicker.core.domain.IRepository
import com.buzbuz.smartautoclicker.core.domain.ScenarioExtensionsRepository
import com.buzbuz.smartautoclicker.core.domain.model.extensions.MenuItemType
import com.buzbuz.smartautoclicker.core.processing.domain.SmartProcessingRepository
import com.buzbuz.smartautoclicker.feature.smart.config.ui.common.formatters.toNaturalDisplayString

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

import javax.inject.Inject

/** View model for the [LaunchMenuDialog]: the answers asked to the user before starting the loaded scenario. */
class LaunchMenuViewModel @Inject constructor(
    smartProcessingRepository: SmartProcessingRepository,
    private val repository: IRepository,
    private val extensionsRepository: ScenarioExtensionsRepository,
) : ViewModel() {

    private val scenarioId: Long? = smartProcessingRepository.scenarioId.value?.databaseId

    private val scenarioName: MutableStateFlow<String> = MutableStateFlow("")
    private val entries: MutableStateFlow<List<LaunchMenuEntry>?> = MutableStateFlow(null)
    /** The answer of the user for each counter, by counter name. */
    private val answers: MutableStateFlow<Map<String, Answer>> = MutableStateFlow(emptyMap())

    val uiState: StateFlow<LaunchMenuUiState?> = combine(scenarioName, entries, answers) { name, menuEntries, userAnswers ->
        menuEntries ?: return@combine null

        val items = menuEntries.map { entry -> entry.toUiItem(userAnswers[entry.item.counterName]) }
        LaunchMenuUiState(
            scenarioName = name,
            items = items,
            canStart = items.none { it is LaunchMenuItemUi.Number && it.error != null },
        )
    }.stateIn(viewModelScope, SharingStarted.Eagerly, null)

    init {
        viewModelScope.launch { load() }
    }

    fun setSwitch(counterName: String, isChecked: Boolean) {
        answers.update { it + (counterName to Answer.Switch(isChecked)) }
    }

    fun setChoice(counterName: String, optionIndex: Int) {
        answers.update { it + (counterName to Answer.Choice(optionIndex)) }
    }

    fun setNumber(counterName: String, text: String) {
        answers.update { it + (counterName to Answer.Number(text)) }
    }

    /**
     * Validate the answers and, if they are all valid, save them as the last values of the menu items.
     * @return the start value of each asked counter, or null if an answer is invalid (nothing is saved then).
     */
    suspend fun start(): Map<String, Double>? {
        val id = scenarioId ?: return null
        val menuEntries = entries.value ?: return null
        val userAnswers = answers.value

        val values = LinkedHashMap<String, Double>()
        menuEntries.forEach { entry ->
            val value = entry.answerValue(userAnswers[entry.item.counterName]) ?: return null
            values[entry.item.counterName] = value
        }

        extensionsRepository.rememberAnswers(id, values)
        return values
    }

    private suspend fun load() {
        val id = scenarioId
        if (id == null) {
            entries.value = emptyList()
            return
        }

        scenarioName.value = repository.getScenario(id)?.name ?: ""
        val menuEntries = loadLaunchMenuEntries(id, repository, extensionsRepository)
        answers.value = menuEntries.associate { entry -> entry.item.counterName to entry.initialAnswer() }
        entries.value = menuEntries
    }
}

/** The answer given by the user for one item. */
private sealed class Answer {
    data class Switch(val isChecked: Boolean) : Answer()
    data class Choice(val index: Int) : Answer()
    data class Number(val text: String) : Answer()
}

/** The prefilled answer: the last value, else the counter default. CHOICE falls back to the first option. */
private fun LaunchMenuEntry.initialAnswer(): Answer {
    val value = item.lastValue ?: counter.defaultValue
    return when (item.type) {
        MenuItemType.SWITCH -> Answer.Switch(value != 0.0)
        MenuItemType.CHOICE -> Answer.Choice(item.options.indexOfFirst { it.value == value }.coerceAtLeast(0))
        MenuItemType.NUMBER -> Answer.Number(value.toNaturalDisplayString())
    }
}

/** @return the start value of this entry for the given answer, or null if the answer is not valid. */
private fun LaunchMenuEntry.answerValue(answer: Answer?): Double? =
    when (val current = answer ?: initialAnswer()) {
        is Answer.Switch -> if (current.isChecked) 1.0 else 0.0
        is Answer.Choice -> item.options.getOrNull(current.index)?.value
        is Answer.Number -> current.text.parseFiniteNumber()?.takeIf { numberError(it) == null }
    }

private fun LaunchMenuEntry.numberError(text: String): NumberError? {
    if (text.isBlank()) return NumberError.EMPTY
    val value = text.parseFiniteNumber() ?: return NumberError.INVALID
    return numberError(value)
}

private fun LaunchMenuEntry.numberError(value: Double): NumberError? {
    val min = item.min
    val max = item.max
    return if ((min != null && value < min) || (max != null && value > max)) NumberError.OUT_OF_RANGE else null
}

private fun LaunchMenuEntry.toUiItem(answer: Answer?): LaunchMenuItemUi =
    when (val current = answer ?: initialAnswer()) {
        is Answer.Switch -> LaunchMenuItemUi.Switch(
            counterName = item.counterName,
            label = item.label,
            isChecked = current.isChecked,
        )

        is Answer.Choice -> LaunchMenuItemUi.Choice(
            counterName = item.counterName,
            label = item.label,
            optionLabels = item.options.map { it.label },
            selectedIndex = current.index,
        )

        is Answer.Number -> LaunchMenuItemUi.Number(
            counterName = item.counterName,
            label = item.label,
            text = current.text,
            minText = item.min?.toNaturalDisplayString(),
            maxText = item.max?.toNaturalDisplayString(),
            error = numberError(current.text),
        )
    }

/** @return the number in this text if it is a finite number, null if not. */
internal fun String.parseFiniteNumber(): Double? =
    trim().toDoubleOrNull()?.takeIf { it.isFinite() }
