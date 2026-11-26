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

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope

import com.buzbuz.smartautoclicker.core.domain.IRepository
import com.buzbuz.smartautoclicker.core.domain.ScenarioExtensionsRepository
import com.buzbuz.smartautoclicker.feature.smart.config.domain.EditionRepository
import com.buzbuz.smartautoclicker.feature.smart.config.domain.usecase.counter.hostDatabaseId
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
 * View model for the [ModuleConfigDialog]: how the host calls one of its modules, and when it loads it.
 *
 * The include is written to the database directly on save, independently of the scenario edition.
 */
class ModuleConfigViewModel @Inject constructor(
    private val editionRepository: EditionRepository,
    private val repository: IRepository,
    private val extensionsRepository: ScenarioExtensionsRepository,
) : ViewModel() {

    private var moduleScenarioId: Long? = null
    private var hostId: Long? = null

    /** The settings being edited. Null until loaded. */
    private val editedConfig: MutableStateFlow<EditedModuleConfig?> = MutableStateFlow(null)

    val uiState: StateFlow<ModuleConfigUiState?> = editedConfig
        .map { it?.toUiState() }
        .stateIn(viewModelScope, SharingStarted.Eagerly, null)

    /** Set the module to configure and load its current settings. Ignored if already set to that module. */
    fun setModule(scenarioId: Long) {
        if (moduleScenarioId == scenarioId) return
        moduleScenarioId = scenarioId
        hostId = editionRepository.editionState.getScenario().hostDatabaseId()

        viewModelScope.launch { load(scenarioId) }
    }

    /** Set the counter calling the module, null for none. Without a call counter, the host is always paused. */
    fun setCallCounter(name: String?) = edit {
        if (name == null) copy(callCounter = null, pauseHost = true)
        else copy(callCounter = name)
    }

    /** Ignored without a call counter. */
    fun setPauseHost(pause: Boolean) = edit {
        if (callCounter == null) this
        else copy(pauseHost = pause)
    }

    /** Set the host counter conditioning the loading of the module, null to always load it. */
    fun setLoadWhenCounter(name: String?) = edit { copy(loadWhenCounter = name) }

    fun setLoadWhenValue(text: String) = edit { copy(loadWhenValueText = text) }

    /**
     * Write the settings in the include of this module. The other includes are kept as they are.
     *
     * @return true if the include has been written, false if the settings can't be saved.
     */
    suspend fun save(): Boolean {
        val edited = editedConfig.value ?: return false
        val host = hostId ?: return false
        val moduleId = moduleScenarioId ?: return false
        if (!edited.toUiState().canBeSaved) return false

        val current = extensionsRepository.getIncludes(host)
        val index = current.indexOfFirst { it.moduleScenarioId == moduleId }
        if (index < 0) return false

        val loadWhenCounter = edited.loadWhenCounter
        val updated = current[index].copy(
            callCounter = edited.callCounter,
            pauseHost = if (edited.callCounter == null) true else edited.pauseHost,
            loadWhenCounter = loadWhenCounter,
            loadWhenValue = if (loadWhenCounter == null) null else edited.loadWhenValueText.parseFiniteNumber(),
        )

        extensionsRepository.setIncludes(
            host,
            current.toMutableList()
                .apply { set(index, updated) }
                .mapIndexed { position, include -> include.copy(position = position) },
        )
        return true
    }

    private fun edit(block: EditedModuleConfig.() -> EditedModuleConfig) {
        editedConfig.update { current ->
            if (current == null || !current.isConfigurable) current
            else current.block()
        }
    }

    private suspend fun load(scenarioId: Long) {
        val host = hostId
        val include = host?.let { extensionsRepository.getIncludes(it).find { include -> include.moduleScenarioId == scenarioId } }

        if (host == null || include == null) {
            editedConfig.value = EditedModuleConfig(
                moduleName = include?.moduleName ?: "",
                isConfigurable = false,
                moduleCounterNames = emptyList(),
                hostCounterNames = emptyList(),
                callCounter = null,
                pauseHost = true,
                loadWhenCounter = null,
                loadWhenValueText = "",
            )
            return
        }

        // A stored counter no longer declared is kept selectable, so it is not lost silently.
        val moduleCounterNames = repository.getCounters(scenarioId).map { it.counterName }
            .plus(listOfNotNull(include.callCounter))
            .distinct()
            .sorted()
        val hostCounterNames = repository.getCounters(host).map { it.counterName }
            .plus(listOfNotNull(include.loadWhenCounter))
            .distinct()
            .sorted()

        editedConfig.value = EditedModuleConfig(
            moduleName = include.moduleName,
            isConfigurable = true,
            moduleCounterNames = moduleCounterNames,
            hostCounterNames = hostCounterNames,
            callCounter = include.callCounter,
            pauseHost = if (include.callCounter == null) true else include.pauseHost,
            loadWhenCounter = include.loadWhenCounter,
            loadWhenValueText = include.loadWhenValue?.toNaturalDisplayString() ?: "",
        )
    }
}

private data class EditedModuleConfig(
    val moduleName: String,
    val isConfigurable: Boolean,
    val moduleCounterNames: List<String>,
    val hostCounterNames: List<String>,
    val callCounter: String?,
    val pauseHost: Boolean,
    val loadWhenCounter: String?,
    val loadWhenValueText: String,
)

private fun EditedModuleConfig.toUiState(): ModuleConfigUiState {
    val loadWhenValueError = loadWhenCounter != null && loadWhenValueText.parseFiniteNumber() == null

    return ModuleConfigUiState(
        moduleName = moduleName,
        isConfigurable = isConfigurable,
        callCounterNames = moduleCounterNames,
        callCounter = callCounter,
        isPauseHostEnabled = callCounter != null,
        pauseHost = pauseHost,
        loadWhenCounterNames = hostCounterNames,
        loadWhenCounter = loadWhenCounter,
        loadWhenValueText = loadWhenValueText,
        loadWhenValueError = loadWhenValueError,
        canBeSaved = isConfigurable && !loadWhenValueError,
    )
}
