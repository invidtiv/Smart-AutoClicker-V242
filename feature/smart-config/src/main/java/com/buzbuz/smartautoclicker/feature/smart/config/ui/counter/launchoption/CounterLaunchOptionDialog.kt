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
import com.buzbuz.smartautoclicker.core.ui.bindings.dropdown.setItems
import com.buzbuz.smartautoclicker.core.ui.bindings.dropdown.setSelectedItem
import com.buzbuz.smartautoclicker.core.ui.bindings.fields.setChecked
import com.buzbuz.smartautoclicker.core.ui.bindings.fields.setDescription
import com.buzbuz.smartautoclicker.core.ui.bindings.fields.setError
import com.buzbuz.smartautoclicker.core.ui.bindings.fields.setOnClickListener
import com.buzbuz.smartautoclicker.core.ui.bindings.fields.setOnTextChangedListener
import com.buzbuz.smartautoclicker.core.ui.bindings.fields.setText
import com.buzbuz.smartautoclicker.core.ui.bindings.fields.setTitle
import com.buzbuz.smartautoclicker.feature.smart.config.R
import com.buzbuz.smartautoclicker.feature.smart.config.databinding.DialogCounterLaunchOptionBinding
import com.buzbuz.smartautoclicker.feature.smart.config.databinding.ItemLaunchOptionChoiceBinding
import com.buzbuz.smartautoclicker.feature.smart.config.di.ScenarioConfigViewModelsEntryPoint

import com.google.android.material.bottomsheet.BottomSheetDialog
import com.google.android.material.textfield.TextInputLayout

import kotlinx.coroutines.launch

/**
 * Dialog editing the "Ask at launch" settings of a counter.
 *
 * The settings are saved in the scenario launch menu when the user clicks on save, independently of the scenario
 * edition. All logic is in [CounterLaunchOptionViewModel], this only displays it.
 */
class CounterLaunchOptionDialog(
    private val counterName: String,
) : OverlayDialog(R.style.ScenarioConfigTheme) {

    /** View model for this dialog. */
    private val viewModel: CounterLaunchOptionViewModel by viewModels(
        entryPoint = ScenarioConfigViewModelsEntryPoint::class.java,
        creator = { counterLaunchOptionViewModel() },
    )

    private lateinit var viewBinding: DialogCounterLaunchOptionBinding

    /** The option rows currently displayed, by option id. */
    private val optionRows: MutableMap<Long, ItemLaunchOptionChoiceBinding> = mutableMapOf()
    /** The ids of the options in the order they are displayed. */
    private var displayedOptionIds: List<Long>? = null

    private var isSaving: Boolean = false

    override fun onCreateView(): ViewGroup {
        viewModel.setCounter(counterName)

        // Views are created again on recreation: the displayed rows are gone, and a save in progress has been
        // cancelled with the previous lifecycle.
        optionRows.clear()
        displayedOptionIds = null
        isSaving = false

        viewBinding = DialogCounterLaunchOptionBinding.inflate(LayoutInflater.from(context)).apply {
            layoutTopBar.apply {
                dialogTitle.setText(R.string.dialog_title_counter_launch_option)

                setButtonVisibility(DialogNavigationButton.DELETE, View.GONE)
                setButtonVisibility(DialogNavigationButton.SAVE, View.VISIBLE)
                setButtonVisibility(DialogNavigationButton.DISMISS, View.VISIBLE)
                buttonDismiss.setDebouncedOnClickListener { back() }
                buttonSave.setDebouncedOnClickListener { onSaveClicked() }
            }

            fieldEnabled.apply {
                setTitle(context.getString(R.string.field_launch_option_enabled_title))
                setOnClickListener {
                    viewModel.uiState.value?.let { state -> viewModel.setEnabled(!state.isEnabled) }
                }
            }

            fieldLabel.apply {
                textLayout.hint = context.getString(R.string.field_launch_option_label)
                setOnTextChangedListener { viewModel.setLabel(it.toString()) }
            }

            fieldType.setItems(
                label = context.getString(R.string.dropdown_label_launch_option_type),
                items = menuTypeDropdownItems,
                onItemSelected = { item -> viewModel.setType(item.type) },
            )

            fieldMin.apply {
                textLayout.hint = context.getString(R.string.field_launch_option_min)
                textLayout.endIconMode = TextInputLayout.END_ICON_NONE
                setOnTextChangedListener { viewModel.setMin(it.toString()) }
            }
            fieldMax.apply {
                textLayout.hint = context.getString(R.string.field_launch_option_max)
                textLayout.endIconMode = TextInputLayout.END_ICON_NONE
                setOnTextChangedListener { viewModel.setMax(it.toString()) }
            }

            buttonAddOption.setDebouncedOnClickListener { viewModel.addOption() }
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

    private fun updateUi(uiState: CounterLaunchOptionUiState?) {
        uiState ?: return

        viewBinding.apply {
            layoutTopBar.setButtonEnabledState(DialogNavigationButton.SAVE, uiState.canBeSaved)

            textUnsavedCounter.isVisible = !uiState.isConfigurable
            fieldEnabled.apply {
                setChecked(uiState.isEnabled)
                setDescription(
                    context.getString(
                        if (uiState.isEnabled) R.string.field_launch_option_enabled_desc_on
                        else R.string.field_launch_option_enabled_desc_off
                    )
                )
                root.isEnabled = uiState.isConfigurable
                toggleSwitch.isEnabled = uiState.isConfigurable
            }

            layoutSettings.isVisible = uiState.isConfigurable && uiState.isEnabled

            fieldLabel.setText(uiState.label)
            fieldType.setSelectedItem(uiState.typeItem)

            layoutNumber.isVisible = uiState.typeItem == MenuTypeDropdownItem.Number
            fieldMin.setText(uiState.minText, NUMBER_INPUT_TYPE)
            fieldMin.setError(R.string.field_launch_option_error_invalid_number, uiState.minError)
            fieldMax.setText(uiState.maxText, NUMBER_INPUT_TYPE)
            fieldMax.root.error = when {
                uiState.maxError -> context.getString(R.string.field_launch_option_error_invalid_number)
                uiState.rangeError -> context.getString(R.string.field_launch_option_error_range)
                else -> null
            }

            layoutChoice.isVisible = uiState.typeItem == MenuTypeDropdownItem.Choice
            textNoOption.isVisible = uiState.noOptionError
            updateOptions(uiState.options)
        }
    }

    private fun updateOptions(options: List<LaunchOptionChoiceUi>) {
        val ids = options.map { it.id }
        if (ids != displayedOptionIds) {
            viewBinding.optionsContainer.removeAllViews()
            optionRows.clear()
            options.forEach { option ->
                val row = createOptionRow(option.id)
                optionRows[option.id] = row
                viewBinding.optionsContainer.addView(row.root)
            }
            displayedOptionIds = ids
        }

        options.forEach { option -> optionRows[option.id]?.bind(option) }
    }

    private fun createOptionRow(optionId: Long): ItemLaunchOptionChoiceBinding =
        ItemLaunchOptionChoiceBinding.inflate(LayoutInflater.from(context), viewBinding.optionsContainer, false).apply {
            fieldOptionLabel.apply {
                textLayout.hint = context.getString(R.string.field_launch_option_choice_label)
                setOnTextChangedListener { viewModel.setOptionLabel(optionId, it.toString()) }
            }
            fieldOptionValue.apply {
                textLayout.hint = context.getString(R.string.field_launch_option_choice_value)
                textLayout.endIconMode = TextInputLayout.END_ICON_NONE
                setOnTextChangedListener { viewModel.setOptionValue(optionId, it.toString()) }
            }
            buttonMoveUp.setDebouncedOnClickListener { viewModel.moveOptionUp(optionId) }
            buttonMoveDown.setDebouncedOnClickListener { viewModel.moveOptionDown(optionId) }
            buttonRemove.setDebouncedOnClickListener { viewModel.removeOption(optionId) }
        }

    private fun ItemLaunchOptionChoiceBinding.bind(option: LaunchOptionChoiceUi) {
        fieldOptionLabel.setText(option.label)
        fieldOptionLabel.setError(R.string.field_launch_option_choice_error_label, option.labelError)
        fieldOptionValue.setText(option.valueText, NUMBER_INPUT_TYPE)
        fieldOptionValue.setError(R.string.field_launch_option_error_invalid_number, option.valueError)
        buttonMoveUp.isEnabled = option.canMoveUp
        buttonMoveDown.isEnabled = option.canMoveDown
    }

    private fun onSaveClicked() {
        if (isSaving) return
        isSaving = true

        lifecycleScope.launch {
            val saved = viewModel.save()
            isSaving = false
            if (saved) {
                back()
            } else if (viewModel.uiState.value?.canBeSaved == true) {
                // The form is valid, so the counter is gone: there is nothing left to edit.
                Toast.makeText(context, R.string.message_module_config_save_failed, Toast.LENGTH_LONG).show()
                back()
            }
        }
    }
}

private const val NUMBER_INPUT_TYPE =
    InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_FLAG_DECIMAL or InputType.TYPE_NUMBER_FLAG_SIGNED
