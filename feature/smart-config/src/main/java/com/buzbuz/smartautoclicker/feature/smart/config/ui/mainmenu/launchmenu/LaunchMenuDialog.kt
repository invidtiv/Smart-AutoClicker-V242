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

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup

import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle

import com.buzbuz.smartautoclicker.core.common.overlays.base.viewModels
import com.buzbuz.smartautoclicker.core.common.overlays.dialog.OverlayDialog
import com.buzbuz.smartautoclicker.core.ui.bindings.dialogs.DialogNavigationButton
import com.buzbuz.smartautoclicker.core.ui.bindings.dialogs.setButtonVisibility
import com.buzbuz.smartautoclicker.feature.smart.config.R
import com.buzbuz.smartautoclicker.feature.smart.config.databinding.DialogLaunchMenuBinding
import com.buzbuz.smartautoclicker.feature.smart.config.di.ScenarioConfigViewModelsEntryPoint

import com.google.android.material.bottomsheet.BottomSheetDialog

import kotlinx.coroutines.launch

/**
 * Dialog shown before starting a scenario that has launch menu items, asking the user for the start value of the
 * counters.
 *
 * @param onStart called with the start value of each asked counter once the user confirms, after the answers have
 * been saved. The dialog is closed right after. Nothing is called on cancel.
 */
class LaunchMenuDialog(
    private val onStart: (optionValues: Map<String, Double>) -> Unit,
) : OverlayDialog(R.style.ScenarioConfigTheme) {

    /** View model for this dialog. */
    private val viewModel: LaunchMenuViewModel by viewModels(
        entryPoint = ScenarioConfigViewModelsEntryPoint::class.java,
        creator = { launchMenuViewModel() },
    )

    private lateinit var viewBinding: DialogLaunchMenuBinding
    private lateinit var itemsAdapter: LaunchMenuAdapter

    /** True while the answers are being saved, to ignore other clicks on start. */
    private var isStarting: Boolean = false

    override fun onCreateView(): ViewGroup {
        // On recreation, a start in progress has been cancelled with the previous lifecycle.
        isStarting = false

        itemsAdapter = LaunchMenuAdapter(
            onSwitchChanged = viewModel::setSwitch,
            onChoiceSelected = viewModel::setChoice,
            onNumberChanged = viewModel::setNumber,
        )

        viewBinding = DialogLaunchMenuBinding.inflate(LayoutInflater.from(context)).apply {
            layoutTopBar.apply {
                setButtonVisibility(DialogNavigationButton.DELETE, View.GONE)
                setButtonVisibility(DialogNavigationButton.SAVE, View.GONE)
                setButtonVisibility(DialogNavigationButton.DISMISS, View.VISIBLE)
                buttonDismiss.setDebouncedOnClickListener { back() }
            }

            list.adapter = itemsAdapter
            buttonCancel.setDebouncedOnClickListener { back() }
            buttonStart.setDebouncedOnClickListener { onStartClicked() }
        }

        return viewBinding.root
    }

    override fun onDialogCreated(dialog: BottomSheetDialog) {
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                launch { viewModel.uiState.collect(::updateUi) }
            }
        }
    }

    private fun updateUi(uiState: LaunchMenuUiState?) {
        uiState ?: return

        viewBinding.apply {
            layoutTopBar.dialogTitle.text = uiState.scenarioName
            buttonStart.isEnabled = uiState.canStart
            itemsAdapter.submitList(uiState.items)
        }
    }

    private fun onStartClicked() {
        if (isStarting) return
        isStarting = true

        lifecycleScope.launch {
            val values = viewModel.start()
            isStarting = false
            if (values == null) return@launch

            onStart(values)
            back()
        }
    }
}
