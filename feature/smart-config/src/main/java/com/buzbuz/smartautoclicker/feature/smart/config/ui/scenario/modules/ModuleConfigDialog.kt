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

import android.text.InputType
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.Toast

import androidx.core.view.isVisible
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle

import com.buzbuz.smartautoclicker.core.common.overlays.base.viewModels
import com.buzbuz.smartautoclicker.core.common.overlays.dialog.OverlayDialog
import com.buzbuz.smartautoclicker.core.ui.bindings.dialogs.DialogNavigationButton
import com.buzbuz.smartautoclicker.core.ui.bindings.dialogs.setButtonEnabledState
import com.buzbuz.smartautoclicker.core.ui.bindings.dialogs.setButtonVisibility
import com.buzbuz.smartautoclicker.core.ui.bindings.fields.setChecked
import com.buzbuz.smartautoclicker.core.ui.bindings.fields.setDescription
import com.buzbuz.smartautoclicker.core.ui.bindings.fields.setError
import com.buzbuz.smartautoclicker.core.ui.bindings.fields.setOnClickListener
import com.buzbuz.smartautoclicker.core.ui.bindings.fields.setOnTextChangedListener
import com.buzbuz.smartautoclicker.core.ui.bindings.fields.setText
import com.buzbuz.smartautoclicker.core.ui.bindings.fields.setTitle
import com.buzbuz.smartautoclicker.core.ui.databinding.IncludeInputFieldDropdownBinding
import com.buzbuz.smartautoclicker.feature.smart.config.R
import com.buzbuz.smartautoclicker.feature.smart.config.databinding.DialogModuleConfigBinding
import com.buzbuz.smartautoclicker.feature.smart.config.di.ScenarioConfigViewModelsEntryPoint

import com.google.android.material.bottomsheet.BottomSheetDialog
import com.google.android.material.textfield.TextInputLayout

import kotlinx.coroutines.launch

/**
 * Dialog editing how the edited scenario calls one of its modules, and when it loads it.
 *
 * The settings are saved in the include when the user clicks on save, independently of the scenario edition. All logic
 * is in [ModuleConfigViewModel], this only displays it.
 */
class ModuleConfigDialog(
    private val moduleScenarioId: Long,
) : OverlayDialog(R.style.ScenarioConfigTheme) {

    /** View model for this dialog. */
    private val viewModel: ModuleConfigViewModel by viewModels(
        entryPoint = ScenarioConfigViewModelsEntryPoint::class.java,
        creator = { moduleConfigViewModel() },
    )

    private lateinit var viewBinding: DialogModuleConfigBinding

    /** The counter names in the call counter dropdown, after "None". */
    private var displayedCallCounters: List<String>? = null
    /** The counter names in the "load when" dropdown, after "None". */
    private var displayedLoadWhenCounters: List<String>? = null

    private var isSaving: Boolean = false

    override fun onCreateView(): ViewGroup {
        viewModel.setModule(moduleScenarioId)

        // Views are created again on recreation: the dropdown items must be set again, and a save in progress has been
        // cancelled with the previous lifecycle.
        displayedCallCounters = null
        displayedLoadWhenCounters = null
        isSaving = false

        viewBinding = DialogModuleConfigBinding.inflate(LayoutInflater.from(context)).apply {
            layoutTopBar.apply {
                setButtonVisibility(DialogNavigationButton.DELETE, View.GONE)
                setButtonVisibility(DialogNavigationButton.SAVE, View.VISIBLE)
                setButtonVisibility(DialogNavigationButton.DISMISS, View.VISIBLE)
                buttonDismiss.setDebouncedOnClickListener { back() }
                buttonSave.setDebouncedOnClickListener { onSaveClicked() }
            }

            fieldCallCounter.setupCounterDropdown(R.string.dropdown_label_module_call_counter) { position ->
                viewModel.setCallCounter(displayedCallCounters.counterAt(position))
            }

            fieldPauseHost.apply {
                setTitle(context.getString(R.string.field_module_pause_host_title))
                setOnClickListener {
                    viewModel.uiState.value?.let { state ->
                        if (state.isPauseHostEnabled) viewModel.setPauseHost(!state.pauseHost)
                    }
                }
            }

            fieldLoadWhenCounter.setupCounterDropdown(R.string.dropdown_label_module_load_when) { position ->
                viewModel.setLoadWhenCounter(displayedLoadWhenCounters.counterAt(position))
            }

            fieldLoadWhenValue.apply {
                textLayout.hint = context.getString(R.string.field_module_load_when_value)
                textLayout.endIconMode = TextInputLayout.END_ICON_NONE
                setOnTextChangedListener { viewModel.setLoadWhenValue(it.toString()) }
            }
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

    private fun updateUi(uiState: ModuleConfigUiState?) {
        uiState ?: return

        viewBinding.apply {
            layoutTopBar.dialogTitle.text = context.getString(R.string.dialog_title_module_config, uiState.moduleName)
            layoutTopBar.setButtonEnabledState(DialogNavigationButton.SAVE, uiState.canBeSaved)

            textNotConfigurable.isVisible = !uiState.isConfigurable
            layoutSettings.isVisible = uiState.isConfigurable

            if (uiState.callCounterNames != displayedCallCounters) {
                fieldCallCounter.setCounterItems(uiState.callCounterNames)
                displayedCallCounters = uiState.callCounterNames
            }
            fieldCallCounter.setSelectedCounter(uiState.callCounter)

            fieldPauseHost.apply {
                setChecked(uiState.pauseHost)
                setDescription(
                    context.getString(
                        when {
                            !uiState.isPauseHostEnabled -> R.string.field_module_pause_host_desc_disabled
                            uiState.pauseHost -> R.string.field_module_pause_host_desc_on
                            else -> R.string.field_module_pause_host_desc_off
                        }
                    )
                )
                root.isEnabled = uiState.isPauseHostEnabled
                toggleSwitch.isEnabled = uiState.isPauseHostEnabled
            }

            if (uiState.loadWhenCounterNames != displayedLoadWhenCounters) {
                fieldLoadWhenCounter.setCounterItems(uiState.loadWhenCounterNames)
                displayedLoadWhenCounters = uiState.loadWhenCounterNames
            }
            fieldLoadWhenCounter.setSelectedCounter(uiState.loadWhenCounter)

            fieldLoadWhenValue.root.isVisible = uiState.loadWhenCounter != null
            fieldLoadWhenValue.setText(uiState.loadWhenValueText, NUMBER_INPUT_TYPE)
            fieldLoadWhenValue.setError(R.string.field_module_load_when_value_error, uiState.loadWhenValueError)
        }
    }

    private fun IncludeInputFieldDropdownBinding.setupCounterDropdown(labelRes: Int, onSelected: (position: Int) -> Unit) {
        textLayout.isHintEnabled = true
        textLayout.hint = root.context.getString(labelRes)
        textLayout.endIconMode = TextInputLayout.END_ICON_DROPDOWN_MENU
        textField.setOnItemClickListener { _, _, position, _ -> onSelected(position) }
    }

    /** Set the dropdown items: "None", then the counters. */
    private fun IncludeInputFieldDropdownBinding.setCounterItems(counterNames: List<String>) {
        textField.setSimpleItems(
            (listOf(root.context.getString(R.string.dropdown_item_module_counter_none)) + counterNames).toTypedArray()
        )
    }

    private fun IncludeInputFieldDropdownBinding.setSelectedCounter(counterName: String?) {
        textField.setText(counterName ?: root.context.getString(R.string.dropdown_item_module_counter_none), false)
    }

    /** The counter at this dropdown position, null for "None" (position 0). */
    private fun List<String>?.counterAt(position: Int): String? =
        if (position <= 0) null else this?.getOrNull(position - 1)

    private fun onSaveClicked() {
        if (isSaving) return
        isSaving = true

        lifecycleScope.launch {
            val saved = viewModel.save()
            isSaving = false
            if (saved) {
                back()
            } else if (viewModel.uiState.value?.canBeSaved == true) {
                // The form is valid, so the include is gone: there is nothing left to edit.
                Toast.makeText(context, R.string.message_module_config_save_failed, Toast.LENGTH_LONG).show()
                back()
            }
        }
    }
}

private const val NUMBER_INPUT_TYPE =
    InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_FLAG_DECIMAL or InputType.TYPE_NUMBER_FLAG_SIGNED
