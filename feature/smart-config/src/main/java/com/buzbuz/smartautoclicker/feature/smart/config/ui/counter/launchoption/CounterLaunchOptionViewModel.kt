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

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope

import com.buzbuz.smartautoclicker.core.domain.IRepository
import com.buzbuz.smartautoclicker.core.domain.ScenarioExtensionsRepository
import com.buzbuz.smartautoclicker.core.domain.model.extensions.MenuItem
import com.buzbuz.smartautoclicker.core.domain.model.extensions.MenuItemType
import com.buzbuz.smartautoclicker.core.domain.model.extensions.MenuOption
import com.buzbuz.smartautoclicker.feature.smart.config.domain.EditionRepository
import com.buzbuz.smartautoclicker.feature.smart.config.ui.common.formatters.toNaturalDisplayString
import com.buzbuz.smartautoclicker.feature.smart.config.ui.mainmenu.launchmenu.parseFiniteNumber

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

import javax.inject.Inject

/**
 * View model for the [CounterLaunchOptionDialog]: the "Ask at launch" settings of one counter.
 *
 * The menu item is written to the database directly on save, independently of the scenario edition.
 */
class CounterLaunchOptionViewModel @Inject constructor(
    private val editionRepository: EditionRepository,
    private val repository: IRepository,
    private val extensionsRepository: ScenarioExtensionsRepository,
) : ViewModel() {

    private var counterName: String? = null
    private var scenarioId: Long? = null
    private var lastOptionId: Long = 0

    /** The settings being edited. Null until loaded. */
    private val editedOption: MutableStateFlow<EditedLaunchOption?> = MutableStateFlow(null)

    val uiState: StateFlow<CounterLaunchOptionUiState?> = editedOption
        .map { it?.toUiState() }
        .stateIn(viewModelScope, SharingStarted.Eagerly, null)

    /** Set the counter to configure and load its current settings. Ignored if already set to that counter. */
    fun setCounter(name: String) {
        if (counterName == name) return
        counterName = name
        scenarioId = editionRepository.editionState.getScenario()?.id?.databaseId

        viewModelScope.launch { load(name) }
    }

    fun setEnabled(enabled: Boolean) = edit { copy(isEnabled = enabled) }

    fun setLabel(label: String) = edit { copy(label = label) }

    fun setType(type: MenuItemType) = edit { copy(type = type) }

    fun setMin(text: String) = edit { copy(minText = text) }

    fun setMax(text: String) = edit { copy(maxText = text) }

    fun addOption() = edit {
        copy(options = options + EditedChoice(id = ++lastOptionId, label = "", valueText = options.size.toString()))
    }

    fun removeOption(id: Long) = edit { copy(options = options.filterNot { it.id == id }) }

    fun moveOptionUp(id: Long) = edit { copy(options = options.moved(id, -1)) }

    fun moveOptionDown(id: Long) = edit { copy(options = options.moved(id, 1)) }

    fun setOptionLabel(id: Long, label: String) = edit {
        copy(options = options.map { if (it.id == id) it.copy(label = label) else it })
    }

    fun setOptionValue(id: Long, valueText: String) = edit {
        copy(options = options.map { if (it.id == id) it.copy(valueText = valueText) else it })
    }

    /**
     * Write the settings to the scenario menu: replace or add the item of this counter (new items go last), or remove
     * it if "Ask at launch" is disabled. The items of the other counters are kept as they are.
     *
     * @return true if the menu has been written (or nothing had to change), false if the settings can't be saved.
     */
    suspend fun save(): Boolean {
        val edited = editedOption.value ?: return false
        val id = scenarioId ?: return false
        if (!edited.toUiState().canBeSaved) return false

        val current = extensionsRepository.getMenuItems(id)
        val existingIndex = current.indexOfFirst { it.counterName == edited.counterName }
        val existing = current.getOrNull(existingIndex)

        val newItems = when {
            !edited.isEnabled && existing == null -> return true
            !edited.isEnabled -> current.filterIndexed { index, _ -> index != existingIndex }
            existing != null -> current.toMutableList().apply {
                set(existingIndex, edited.toMenuItem(id, existing.position, existing))
            }
            else -> current + edited.toMenuItem(id, current.size, null)
        }

        extensionsRepository.setMenuItems(id, newItems)
        return true
    }

    private fun edit(block: EditedLaunchOption.() -> EditedLaunchOption) {
        editedOption.update { current ->
            if (current == null || !current.isConfigurable) current
            else current.block()
        }
    }

    private suspend fun load(name: String) {
        val id = scenarioId
        val isSaved = id != null && repository.getCounters(id).any { it.counterName == name }
        val existing = id?.let { extensionsRepository.getMenuItems(it).find { item -> item.counterName == name } }

        editedOption.value = EditedLaunchOption(
            counterName = name,
            isConfigurable = isSaved,
            isEnabled = existing != null,
            label = existing?.label ?: name,
            type = existing?.type ?: MenuItemType.NUMBER,
            options = existing?.options?.map { option ->
                EditedChoice(id = ++lastOptionId, label = option.label, valueText = option.value.toNaturalDisplayString())
            } ?: emptyList(),
            minText = existing?.min?.toNaturalDisplayString() ?: "",
            maxText = existing?.max?.toNaturalDisplayString() ?: "",
        )
    }
}

private data class EditedLaunchOption(
    val counterName: String,
    val isConfigurable: Boolean,
    val isEnabled: Boolean,
    val label: String,
    val type: MenuItemType,
    val options: List<EditedChoice>,
    val minText: String,
    val maxText: String,
)

private data class EditedChoice(
    val id: Long,
    val label: String,
    val valueText: String,
)

private fun EditedLaunchOption.toUiState(): CounterLaunchOptionUiState {
    val min = minText.parseFiniteNumber()
    val max = maxText.parseFiniteNumber()
    val minError = minText.isNotBlank() && min == null
    val maxError = maxText.isNotBlank() && max == null
    val rangeError = min != null && max != null && min > max

    val choices = options.mapIndexed { index, choice ->
        LaunchOptionChoiceUi(
            id = choice.id,
            label = choice.label,
            valueText = choice.valueText,
            labelError = choice.label.isBlank(),
            valueError = choice.valueText.parseFiniteNumber() == null,
            canMoveUp = index > 0,
            canMoveDown = index < options.lastIndex,
        )
    }
    val noOptionError = type == MenuItemType.CHOICE && options.isEmpty()

    val isValid = when (type) {
        MenuItemType.SWITCH -> true
        MenuItemType.CHOICE -> !noOptionError && choices.none { it.labelError || it.valueError }
        MenuItemType.NUMBER -> !minError && !maxError && !rangeError
    }

    return CounterLaunchOptionUiState(
        counterName = counterName,
        isConfigurable = isConfigurable,
        isEnabled = isEnabled,
        label = label,
        typeItem = type.toDropdownItem(),
        options = choices,
        minText = minText,
        maxText = maxText,
        minError = minError,
        maxError = maxError,
        rangeError = rangeError,
        noOptionError = noOptionError,
        canBeSaved = isConfigurable && (!isEnabled || isValid),
    )
}

/** Build the menu item, keeping the last answer only if the type has not changed. */
private fun EditedLaunchOption.toMenuItem(scenarioId: Long, position: Int, existing: MenuItem?): MenuItem =
    MenuItem(
        scenarioId = scenarioId,
        counterName = counterName,
        position = position,
        label = label.trim().ifEmpty { counterName },
        type = type,
        options =
            if (type == MenuItemType.CHOICE) options.map { MenuOption(it.label.trim(), it.valueText.parseFiniteNumber()!!) }
            else emptyList(),
        min = if (type == MenuItemType.NUMBER) minText.parseFiniteNumber() else null,
        max = if (type == MenuItemType.NUMBER) maxText.parseFiniteNumber() else null,
        lastValue = existing?.takeIf { it.type == type }?.lastValue,
    )

private fun List<EditedChoice>.moved(id: Long, offset: Int): List<EditedChoice> {
    val from = indexOfFirst { it.id == id }
    val to = from + offset
    if (from < 0 || to !in indices) return this

    return toMutableList().apply { add(to, removeAt(from)) }
}
