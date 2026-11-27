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
import android.view.View
import androidx.lifecycle.ViewModel
import com.buzbuz.smartautoclicker.core.common.tutorial.domain.MonitoredViewsManager
import com.buzbuz.smartautoclicker.core.common.tutorial.domain.model.monitoring.MonitoredViewType

import com.buzbuz.smartautoclicker.feature.smart.config.R
import com.buzbuz.smartautoclicker.feature.smart.config.domain.EditionRepository
import com.buzbuz.smartautoclicker.feature.smart.config.domain.usecase.counter.GetModuleCountersUseCase
import com.buzbuz.smartautoclicker.feature.smart.config.domain.usecase.counter.selectableCounters
import com.buzbuz.smartautoclicker.feature.smart.config.ui.common.formatters.toNaturalDisplayString

import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import javax.inject.Inject

class CounterSelectionViewModel @Inject constructor(
    @ApplicationContext context: Context,
    editionRepository: EditionRepository,
    private val monitoredViewsManager: MonitoredViewsManager,
    getModuleCountersUseCase: GetModuleCountersUseCase,
) : ViewModel() {

    /** True to also list the counters of the modules included in the edited scenario. */
    private val showModuleCounters: MutableStateFlow<Boolean> = MutableStateFlow(false)

    @OptIn(ExperimentalCoroutinesApi::class)
    val counterNames: Flow<List<CounterSelectionUiItem>> = combine(
        editionRepository.editionState.allEditedCountersFlow,
        showModuleCounters.flatMapLatest { show ->
            if (show) getModuleCountersUseCase() else flowOf(emptyList())
        },
    ) { hostCounters, moduleCounters ->
        selectableCounters(hostCounters, moduleCounters).map { selectable ->
            val counter = selectable.counter
            CounterSelectionUiItem(
                counterName = counter.counterName,
                displayName = selectable.moduleName
                    ?.let { moduleName -> context.getString(R.string.field_counter_name_with_module, counter.counterName, moduleName) }
                    ?: counter.counterName,
                counterStartingValueDesc = context.getString(
                    R.string.field_counter_selection_desc,
                    counter.defaultValue.toNaturalDisplayString(maxFractionDigits = 2),
                )
            )
        }
    }

    /** Also list the counters of the modules included in the edited scenario. Off by default. */
    fun setShowModuleCounters(show: Boolean) {
        showModuleCounters.value = show
    }

    fun monitorCreateCounterView(view: View) {
        monitoredViewsManager.attach(MonitoredViewType.COUNTER_SELECTION_DIALOG_BUTTON_CREATE, view)
    }

    fun stopViewMonitoring() {
        monitoredViewsManager.detach(MonitoredViewType.COUNTER_SELECTION_DIALOG_BUTTON_CREATE)
    }
}
