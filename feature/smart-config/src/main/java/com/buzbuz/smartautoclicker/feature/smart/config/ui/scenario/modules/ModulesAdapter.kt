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

import android.content.Context
import android.view.LayoutInflater
import android.view.ViewGroup

import androidx.core.view.isVisible
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView

import com.buzbuz.smartautoclicker.feature.smart.config.R
import com.buzbuz.smartautoclicker.feature.smart.config.databinding.ItemModuleBinding
import com.buzbuz.smartautoclicker.feature.smart.config.ui.common.formatters.toNaturalDisplayString

/** Adapter for the modules of the [ModulesDialog]. All logic is in [ModulesViewModel], this only displays it. */
class ModulesAdapter(
    private val onConfigureClicked: (ModuleUiItem) -> Unit,
    private val onMoveUpClicked: (ModuleUiItem) -> Unit,
    private val onMoveDownClicked: (ModuleUiItem) -> Unit,
    private val onRemoveClicked: (ModuleUiItem) -> Unit,
) : ListAdapter<ModuleUiItem, ModuleViewHolder>(ModuleDiffCallback) {

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ModuleViewHolder =
        ModuleViewHolder(
            ItemModuleBinding.inflate(LayoutInflater.from(parent.context), parent, false),
            onConfigureClicked,
            onMoveUpClicked,
            onMoveDownClicked,
            onRemoveClicked,
        )

    override fun onBindViewHolder(holder: ModuleViewHolder, position: Int) {
        holder.bind(getItem(position))
    }
}

private object ModuleDiffCallback : DiffUtil.ItemCallback<ModuleUiItem>() {
    override fun areItemsTheSame(oldItem: ModuleUiItem, newItem: ModuleUiItem): Boolean =
        oldItem.moduleScenarioId == newItem.moduleScenarioId && oldItem.name == newItem.name

    override fun areContentsTheSame(oldItem: ModuleUiItem, newItem: ModuleUiItem): Boolean =
        oldItem == newItem
}

class ModuleViewHolder(
    private val binding: ItemModuleBinding,
    onConfigureClicked: (ModuleUiItem) -> Unit,
    onMoveUpClicked: (ModuleUiItem) -> Unit,
    onMoveDownClicked: (ModuleUiItem) -> Unit,
    onRemoveClicked: (ModuleUiItem) -> Unit,
) : RecyclerView.ViewHolder(binding.root) {

    private var item: ModuleUiItem? = null

    init {
        binding.apply {
            root.setOnClickListener { item?.takeIf { it.isConfigurable }?.let(onConfigureClicked) }
            buttonConfigure.setOnClickListener { item?.takeIf { it.isConfigurable }?.let(onConfigureClicked) }
            buttonMoveUp.setOnClickListener { item?.let(onMoveUpClicked) }
            buttonMoveDown.setOnClickListener { item?.let(onMoveDownClicked) }
            buttonRemove.setOnClickListener { item?.let(onRemoveClicked) }
        }
    }

    fun bind(newItem: ModuleUiItem) {
        item = newItem

        binding.apply {
            textName.text = newItem.name
            textMissing.isVisible = newItem.isMissing
            textDescription.isVisible = !newItem.isMissing
            textDescription.text = root.context.getModuleDescription(newItem)

            buttonConfigure.isVisible = newItem.isConfigurable
            buttonMoveUp.isEnabled = newItem.canMoveUp
            buttonMoveDown.isEnabled = newItem.canMoveDown
        }
    }
}

private fun Context.getModuleDescription(item: ModuleUiItem): String {
    val call = when {
        item.callCounter == null -> getString(R.string.item_desc_module_always_running)
        item.pauseHost -> getString(R.string.item_desc_module_called_pause, item.callCounter)
        else -> getString(R.string.item_desc_module_called, item.callCounter)
    }
    val loadWhen = item.loadWhenCounter?.let { counter ->
        getString(R.string.item_desc_module_load_when, counter, item.loadWhenValue?.toNaturalDisplayString() ?: "?")
    }

    return if (loadWhen == null) call else "$call\n$loadWhen"
}
