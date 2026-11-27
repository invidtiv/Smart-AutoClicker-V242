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

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup

import androidx.core.view.isVisible
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle

import com.buzbuz.smartautoclicker.core.common.overlays.base.viewModels
import com.buzbuz.smartautoclicker.core.common.overlays.dialog.OverlayDialog
import com.buzbuz.smartautoclicker.core.ui.bindings.dialogs.DialogNavigationButton
import com.buzbuz.smartautoclicker.core.ui.bindings.dialogs.setButtonVisibility
import com.buzbuz.smartautoclicker.feature.smart.config.R
import com.buzbuz.smartautoclicker.feature.smart.config.databinding.DialogModulesBinding
import com.buzbuz.smartautoclicker.feature.smart.config.di.ScenarioConfigViewModelsEntryPoint
import com.buzbuz.smartautoclicker.feature.smart.config.ui.common.dialogs.showDeleteConfirmationDialog

import com.google.android.material.bottomsheet.BottomSheetDialog
import com.google.android.material.textfield.TextInputLayout

import kotlinx.coroutines.launch

/**
 * Dialog listing the modules included in the edited scenario.
 *
 * Every change is saved right away, independently of the scenario edition. All logic is in [ModulesViewModel], this
 * only displays it.
 */
class ModulesDialog : OverlayDialog(R.style.ScenarioConfigTheme) {

    /** View model for this dialog. */
    private val viewModel: ModulesViewModel by viewModels(
        entryPoint = ScenarioConfigViewModelsEntryPoint::class.java,
        creator = { modulesViewModel() },
    )

    private lateinit var viewBinding: DialogModulesBinding
    private lateinit var modulesAdapter: ModulesAdapter

    /** The candidates currently in the "add" dropdown, in the displayed order. */
    private var displayedCandidates: List<ModuleCandidate>? = null

    override fun onCreateView(): ViewGroup {
        // Views are created again on recreation: the dropdown items must be set again.
        displayedCandidates = null

        modulesAdapter = ModulesAdapter(
            onConfigureClicked = { item -> debounceUserInteraction { showModuleConfigDialog(item) } },
            onMoveUpClicked = { item -> debounceUserInteraction { viewModel.moveModuleUp(item.position, item.moduleScenarioId, item.name) } },
            onMoveDownClicked = { item -> debounceUserInteraction { viewModel.moveModuleDown(item.position, item.moduleScenarioId, item.name) } },
            onRemoveClicked = { item -> debounceUserInteraction { showRemoveConfirmation(item) } },
        )

        viewBinding = DialogModulesBinding.inflate(LayoutInflater.from(context)).apply {
            layoutTopBar.apply {
                dialogTitle.setText(R.string.dialog_title_modules)

                setButtonVisibility(DialogNavigationButton.DELETE, View.GONE)
                setButtonVisibility(DialogNavigationButton.SAVE, View.GONE)
                setButtonVisibility(DialogNavigationButton.DISMISS, View.VISIBLE)
                buttonDismiss.setDebouncedOnClickListener { back() }
            }

            fieldAddModule.apply {
                textLayout.isHintEnabled = true
                textLayout.hint = context.getString(R.string.dropdown_label_module_add)
                textLayout.endIconMode = TextInputLayout.END_ICON_DROPDOWN_MENU
                textField.setOnItemClickListener { _, _, position, _ ->
                    displayedCandidates?.getOrNull(position)?.let { candidate -> viewModel.addModule(candidate.scenarioId) }
                    textField.setText("", false)
                }
            }

            list.adapter = modulesAdapter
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

    private fun updateUi(uiState: ModulesUiState?) {
        uiState ?: return

        viewBinding.apply {
            textUnsaved.isVisible = !uiState.isAvailable
            fieldAddModule.root.isVisible = uiState.isAvailable
            textNoCandidate.isVisible = uiState.isAvailable && uiState.candidates.isEmpty()
            textEmpty.isVisible = uiState.isAvailable && uiState.items.isEmpty()

            fieldAddModule.textLayout.isEnabled = uiState.candidates.isNotEmpty()
            if (uiState.candidates != displayedCandidates) {
                fieldAddModule.textField.setSimpleItems(uiState.candidates.map { it.name }.toTypedArray())
                displayedCandidates = uiState.candidates
            }

            modulesAdapter.submitList(uiState.items)
        }
    }

    private fun showRemoveConfirmation(item: ModuleUiItem) {
        context.showDeleteConfirmationDialog {
            viewModel.removeModule(item.position, item.moduleScenarioId, item.name)
        }
    }

    private fun showModuleConfigDialog(item: ModuleUiItem) {
        val moduleId = item.moduleScenarioId ?: return
        if (!item.isConfigurable) return

        overlayManager.navigateTo(
            context = context,
            newOverlay = ModuleConfigDialog(moduleScenarioId = moduleId),
            hideCurrent = false,
        )
    }
}
