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
package com.buzbuz.smartautoclicker.feature.backup.domain

import com.buzbuz.smartautoclicker.feature.backup.data.smart.BackupInclude

/** A scenario of the zip being imported, as seen by the [BackupImportPlanner]. */
internal data class ImportCandidate(val name: String, val includes: List<BackupInclude>)

/** A scenario already present on the device. */
internal data class ExistingScenario(val id: Long, val name: String)

/**
 * What to do with the scenarios of a zip.
 *
 * @param insertOrder indexes (in the candidate list) of the scenarios to insert, in insertion order.
 * @param reusedIndexes indexes of the scenarios that are not inserted, the existing one being used instead.
 * @param reusedModuleNames names of the reused modules, without duplicates.
 */
internal class ImportPlan(
    val insertOrder: List<Int>,
    val reusedIndexes: Set<Int>,
    val reusedModuleNames: List<String>,
    private val existingIdByName: Map<String, Long>,
) {

    /**
     * Resolves the includes of an inserted scenario to their module id, by name.
     * A scenario inserted from the zip comes first, then the existing one (the most recently created), else null.
     *
     * A scenario is never linked to itself: an id equal to [hostId] is skipped.
     *
     * @param hostId the id the includes' host has been inserted with.
     * @param insertedIdByName the ids of the scenarios inserted from the zip, by name.
     */
    fun resolve(
        hostId: Long,
        includes: List<BackupInclude>,
        insertedIdByName: Map<String, Long>,
    ): List<Pair<BackupInclude, Long?>> =
        includes.map { include ->
            include to (
                insertedIdByName[include.moduleName]?.takeIf { it != hostId }
                    ?: existingIdByName[include.moduleName]?.takeIf { it != hostId }
            )
        }
}

/** Decides which scenarios of a zip are inserted, which are reused, and in which order. No Android dependency. */
internal object BackupImportPlanner {

    fun plan(candidates: List<ImportCandidate>, existing: List<ExistingScenario>): ImportPlan {
        // Most recently created = highest id
        val existingIdByName = existing.groupBy { it.name }.mapValues { (_, same) -> same.maxOf { it.id } }

        val reused = candidates.indices.filter { index ->
            val name = candidates[index].name
            name in existingIdByName && candidates.withIndex().any { (otherIndex, other) ->
                otherIndex != index && other.includes.any { it.moduleName == name }
            }
        }.toSet()

        // Scenarios without includes first (they can be modules), stable otherwise.
        val insertOrder = candidates.indices
            .filter { it !in reused }
            .sortedBy { candidates[it].includes.isNotEmpty() }

        return ImportPlan(
            insertOrder = insertOrder,
            reusedIndexes = reused,
            reusedModuleNames = reused.map { candidates[it].name }.distinct(),
            existingIdByName = existingIdByName,
        )
    }
}

/** Decides which scenarios are written into a backup zip. */
internal object BackupExportPlanner {

    /**
     * Adds to the selection the resolved modules of every selected host, one level only.
     *
     * @param selected the selected scenario ids.
     * @param moduleIdsOf the resolved module ids included by a scenario.
     * @return the selection followed by the added modules, without duplicates.
     */
    suspend fun withModules(selected: List<Long>, moduleIdsOf: suspend (Long) -> List<Long>): List<Long> {
        val result = LinkedHashSet(selected)
        selected.forEach { hostId -> result.addAll(moduleIdsOf(hostId)) }
        return result.toList()
    }
}
