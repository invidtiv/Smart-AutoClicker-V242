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

import android.content.Context
import android.text.InputType
import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView

import com.buzbuz.smartautoclicker.core.ui.bindings.fields.setChecked
import com.buzbuz.smartautoclicker.core.ui.bindings.fields.setOnClickListener
import com.buzbuz.smartautoclicker.core.ui.bindings.fields.setOnTextChangedListener
import com.buzbuz.smartautoclicker.core.ui.bindings.fields.setText
import com.buzbuz.smartautoclicker.core.ui.bindings.fields.setTitle
import com.buzbuz.smartautoclicker.feature.smart.config.R
import com.buzbuz.smartautoclicker.feature.smart.config.databinding.ItemLaunchMenuChoiceBinding
import com.buzbuz.smartautoclicker.feature.smart.config.databinding.ItemLaunchMenuNumberBinding
import com.buzbuz.smartautoclicker.feature.smart.config.databinding.ItemLaunchMenuSwitchBinding

import com.google.android.material.textfield.TextInputLayout

/** Adapter for the items of the [LaunchMenuDialog]. All logic is in [LaunchMenuViewModel], this only displays it. */
class LaunchMenuAdapter(
    private val onSwitchChanged: (counterName: String, isChecked: Boolean) -> Unit,
    private val onChoiceSelected: (counterName: String, optionIndex: Int) -> Unit,
    private val onNumberChanged: (counterName: String, text: String) -> Unit,
) : ListAdapter<LaunchMenuItemUi, RecyclerView.ViewHolder>(LaunchMenuDiffCallback) {

    override fun getItemViewType(position: Int): Int =
        when (getItem(position)) {
            is LaunchMenuItemUi.Switch -> VIEW_TYPE_SWITCH
            is LaunchMenuItemUi.Choice -> VIEW_TYPE_CHOICE
            is LaunchMenuItemUi.Number -> VIEW_TYPE_NUMBER
        }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): RecyclerView.ViewHolder {
        val inflater = LayoutInflater.from(parent.context)
        return when (viewType) {
            VIEW_TYPE_SWITCH -> SwitchViewHolder(
                ItemLaunchMenuSwitchBinding.inflate(inflater, parent, false),
                onSwitchChanged,
            )
            VIEW_TYPE_CHOICE -> ChoiceViewHolder(
                ItemLaunchMenuChoiceBinding.inflate(inflater, parent, false),
                onChoiceSelected,
            )
            else -> NumberViewHolder(
                ItemLaunchMenuNumberBinding.inflate(inflater, parent, false),
                onNumberChanged,
            )
        }
    }

    override fun onBindViewHolder(holder: RecyclerView.ViewHolder, position: Int) {
        when (val item = getItem(position)) {
            is LaunchMenuItemUi.Switch -> (holder as SwitchViewHolder).bind(item)
            is LaunchMenuItemUi.Choice -> (holder as ChoiceViewHolder).bind(item)
            is LaunchMenuItemUi.Number -> (holder as NumberViewHolder).bind(item)
        }
    }
}

private object LaunchMenuDiffCallback : DiffUtil.ItemCallback<LaunchMenuItemUi>() {
    override fun areItemsTheSame(oldItem: LaunchMenuItemUi, newItem: LaunchMenuItemUi): Boolean =
        oldItem.counterName == newItem.counterName && oldItem::class == newItem::class

    override fun areContentsTheSame(oldItem: LaunchMenuItemUi, newItem: LaunchMenuItemUi): Boolean =
        oldItem == newItem
}

private class SwitchViewHolder(
    private val binding: ItemLaunchMenuSwitchBinding,
    onSwitchChanged: (counterName: String, isChecked: Boolean) -> Unit,
) : RecyclerView.ViewHolder(binding.root) {

    private var item: LaunchMenuItemUi.Switch? = null

    init {
        binding.fieldSwitch.setOnClickListener {
            item?.let { current -> onSwitchChanged(current.counterName, !current.isChecked) }
        }
    }

    fun bind(newItem: LaunchMenuItemUi.Switch) {
        item = newItem
        binding.fieldSwitch.apply {
            setTitle(newItem.label)
            setChecked(newItem.isChecked)
        }
    }
}

private class ChoiceViewHolder(
    private val binding: ItemLaunchMenuChoiceBinding,
    onChoiceSelected: (counterName: String, optionIndex: Int) -> Unit,
) : RecyclerView.ViewHolder(binding.root) {

    private var item: LaunchMenuItemUi.Choice? = null

    init {
        binding.fieldDropdown.apply {
            textLayout.endIconMode = TextInputLayout.END_ICON_DROPDOWN_MENU
            textField.setOnItemClickListener { _, _, position, _ ->
                item?.let { current -> onChoiceSelected(current.counterName, position) }
            }
        }
    }

    fun bind(newItem: LaunchMenuItemUi.Choice) {
        val labelsChanged = item?.optionLabels != newItem.optionLabels
        item = newItem

        binding.fieldDropdown.apply {
            textLayout.isHintEnabled = true
            textLayout.hint = newItem.label
            if (labelsChanged) textField.setSimpleItems(newItem.optionLabels.toTypedArray())
            textField.setText(newItem.optionLabels.getOrNull(newItem.selectedIndex) ?: "", false)
        }
    }
}

private class NumberViewHolder(
    private val binding: ItemLaunchMenuNumberBinding,
    onNumberChanged: (counterName: String, text: String) -> Unit,
) : RecyclerView.ViewHolder(binding.root) {

    private var item: LaunchMenuItemUi.Number? = null

    init {
        binding.fieldNumber.apply {
            textLayout.endIconMode = TextInputLayout.END_ICON_NONE
            setOnTextChangedListener { text ->
                item?.let { current -> onNumberChanged(current.counterName, text.toString()) }
            }
        }
    }

    fun bind(newItem: LaunchMenuItemUi.Number) {
        // A recycled view showing another counter must be refreshed even if it has the focus.
        if (item?.counterName != newItem.counterName) binding.fieldNumber.textField.tag = null
        item = newItem

        binding.fieldNumber.apply {
            textLayout.hint = newItem.label
            setText(
                text = newItem.text,
                type = InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_FLAG_DECIMAL or InputType.TYPE_NUMBER_FLAG_SIGNED,
            )
            textLayout.error = newItem.error?.let { error -> root.context.getErrorText(error, newItem) }
        }
    }
}

private fun Context.getErrorText(error: NumberError, item: LaunchMenuItemUi.Number): String =
    when (error) {
        NumberError.EMPTY -> getString(R.string.field_launch_menu_number_error_empty)
        NumberError.INVALID -> getString(R.string.field_launch_menu_number_error_invalid)
        NumberError.OUT_OF_RANGE -> when {
            item.minText != null && item.maxText != null ->
                getString(R.string.field_launch_menu_number_error_range, item.minText, item.maxText)
            item.minText != null -> getString(R.string.field_launch_menu_number_error_min, item.minText)
            else -> getString(R.string.field_launch_menu_number_error_max, item.maxText)
        }
    }

private const val VIEW_TYPE_SWITCH = 1
private const val VIEW_TYPE_CHOICE = 2
private const val VIEW_TYPE_NUMBER = 3
