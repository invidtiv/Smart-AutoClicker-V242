/*
 * Copyright (C) 2024 Kevin Buzeau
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

import android.content.Context
import android.graphics.Point
import android.net.Uri
import android.util.Log

import com.buzbuz.smartautoclicker.core.database.ClickDatabase
import com.buzbuz.smartautoclicker.core.database.entity.CompleteScenario
import com.buzbuz.smartautoclicker.core.domain.IRepository
import com.buzbuz.smartautoclicker.core.domain.ScenarioExtensionsRepository
import com.buzbuz.smartautoclicker.core.dumb.data.database.DumbDatabase
import com.buzbuz.smartautoclicker.core.dumb.domain.IDumbRepository
import com.buzbuz.smartautoclicker.feature.backup.data.BackupEngine
import com.buzbuz.smartautoclicker.feature.backup.data.BackupProgress
import com.buzbuz.smartautoclicker.feature.backup.data.smart.ScenarioBackupExtras
import dagger.hilt.android.qualifiers.ApplicationContext

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.channelFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class BackupRepository @Inject constructor(
    @ApplicationContext context: Context,
    private val dumbDatabase: DumbDatabase,
    private val dumbRepository: IDumbRepository,
    private val smartDatabase: ClickDatabase,
    private val smartRepository: IRepository,
    private val extensionsRepository: ScenarioExtensionsRepository,
) {

    private val backupEngine: BackupEngine = BackupEngine(
        appDataDir = context.filesDir,
        contentResolver = context.contentResolver,
    )

    /**
     * Create a backup of the provided scenario into the provided file.
     *
     * @param zipFileUri the uri of the file to write the backup into. Must be retrieved using the DocumentProvider.
     * @param dumbScenarios the dumb scenarios to backup.
     * @param smartScenarios the smart scenarios to backup.
     * @param screenSize the size of this device screen.
     *
     * @return a flow on the backup creation progress.
     */
    fun createScenarioBackup(
        zipFileUri: Uri,
        dumbScenarios: List<Long>,
        smartScenarios: List<Long>,
        screenSize: Point,
    ) = channelFlow {
        launch {
            // The resolved modules of the selected hosts are exported too
            val exportedIds = try {
                BackupExportPlanner.withModules(smartScenarios) { hostId ->
                    extensionsRepository.getIncludes(hostId).mapNotNull { it.moduleScenarioId }
                }
            } catch (ex: CancellationException) {
                throw ex
            } catch (ex: Exception) {
                Log.e(TAG, "Can't resolve the modules to export", ex)
                smartScenarios
            }

            val exportedScenarios = exportedIds.mapNotNull { smartDatabase.scenarioDao().getCompleteScenario(it) }

            backupEngine.createBackup(
                zipFileUri = zipFileUri,
                dumbScenarios = dumbScenarios.mapNotNull {
                    dumbDatabase.dumbScenarioDao().getDumbScenariosWithAction(it)
                },
                smartScenarios = exportedScenarios,
                smartExtras = readExportExtras(exportedScenarios.map { it.scenario.id }),
                screenSize = screenSize,
                progress = BackupProgress(
                    onError = { send(Backup.Error) },
                    onProgressChanged = { current, max -> send(Backup.Loading(current, max)) },
                    onCompleted = { dumbs, smarts, _, failureCount, compatWarning ->
                        send(Backup.Completed(
                            successCount = dumbs.size + smarts.size,
                            failureCount = failureCount,
                            compatWarning = compatWarning,
                        ))
                    }
                )
            )
        }
    }

    /**
     * Restore a backup of scenarios from the provided file.
     *
     * @param zipFileUri the uri of the file to read the backup from. Must be retrieved using the DocumentProvider.
     * @param screenSize the size of this device screen.
     *
     * @return a flow on the backup import progress.
     */
    fun restoreScenarioBackup(zipFileUri: Uri, screenSize: Point) = channelFlow {
        launch {
            backupEngine.loadBackup(
                zipFileUri,
                screenSize,
                BackupProgress(
                    onError = { send(Backup.Error) },
                    onProgressChanged = { current, max -> send(Backup.Loading(current, max)) },
                    onVerification = { send(Backup.Verification) },
                    onCompleted = { dumbs, smarts, smartExtras, failureCount, compatWarning ->
                        var totalFailures = failureCount

                        val dumbsSnapshot = dumbs.toList()
                        val dumbsSuccess = dumbsSnapshot.toMutableList()
                        dumbsSnapshot.forEach { completeScenario ->
                            if (dumbRepository.addDumbScenarioCopy(completeScenario) == null) {
                                dumbsSuccess.remove(completeScenario)
                                totalFailures++
                            }
                        }

                        val smartsSnapshot = smarts.toList()
                        val extrasSnapshot = smartExtras.toList()
                        val smartImport = importSmartScenarios(smartsSnapshot, extrasSnapshot)
                        totalFailures += smartImport.failureCount

                        send(Backup.Completed(
                            successCount = dumbsSuccess.size + smartImport.insertedCount,
                            failureCount = totalFailures,
                            compatWarning = compatWarning,
                            reusedModules = smartImport.reusedModules,
                            unresolvedIncludes = smartImport.unresolvedIncludes,
                            extensionWarningCount = smartImport.extensionWarningCount,
                        ))
                    }
                )
            )
        }
    }

    /** Reads the menu and includes of the exported scenarios. A failure only drops them from the file. */
    private suspend fun readExportExtras(scenarioIds: List<Long>): Map<Long, ScenarioBackupExtras> =
        buildMap {
            scenarioIds.forEach { id ->
                try {
                    val menu = extensionsRepository.getMenuItems(id).map { it.toBackup() }
                    val includes = extensionsRepository.getIncludes(id).map { it.toBackup() }
                    if (menu.isNotEmpty() || includes.isNotEmpty()) put(id, ScenarioBackupExtras(menu, includes))
                } catch (ex: CancellationException) {
                    throw ex
                } catch (ex: Exception) {
                    Log.e(TAG, "Can't read the menu and includes of scenario $id, they are not exported", ex)
                }
            }
        }

    /**
     * Inserts the smart scenarios of a zip, then restores their menu and includes.
     * @param extras the menu and includes of each scenario, same order as [scenarios].
     */
    private suspend fun importSmartScenarios(
        scenarios: List<CompleteScenario>,
        rawExtras: List<ScenarioBackupExtras>,
    ): SmartImportResult {
        val extras = if (rawExtras.size == scenarios.size) rawExtras else {
            Log.e(TAG, "Extras do not match the scenarios (${rawExtras.size} vs ${scenarios.size}), ignoring them")
            scenarios.map { ScenarioBackupExtras(menu = emptyList(), includes = emptyList()) }
        }

        val existing = try {
            smartRepository.scenarios.first().map { ExistingScenario(it.id.databaseId, it.name) }
        } catch (ex: CancellationException) {
            throw ex
        } catch (ex: Exception) {
            Log.e(TAG, "Can't list the existing scenarios, no module is reused", ex)
            emptyList()
        }

        val plan = BackupImportPlanner.plan(
            candidates = scenarios.mapIndexed { index, scenario ->
                ImportCandidate(scenario.scenario.name, extras.getOrNull(index)?.includes ?: emptyList())
            },
            existing = existing,
        )

        var failures = 0
        val insertedIds = LinkedHashMap<Int, Long>()
        val insertedIdByName = mutableMapOf<String, Long>()
        plan.insertOrder.forEach { index ->
            val newId = smartRepository.addScenarioCopy(scenarios[index])
            if (newId == null) {
                failures++
            } else {
                insertedIds[index] = newId
                insertedIdByName[scenarios[index].scenario.name] = newId
            }
        }

        var warnings = 0
        val unresolved = LinkedHashSet<String>()
        insertedIds.forEach { (index, newId) ->
            val scenarioExtras = extras.getOrNull(index) ?: return@forEach
            if (scenarioExtras.menu.isEmpty() && scenarioExtras.includes.isEmpty()) return@forEach

            try {
                val resolved = plan.resolve(newId, scenarioExtras.includes, insertedIdByName)
                extensionsRepository.setMenuItems(newId, scenarioExtras.menu.mapNotNull { it.toDomain(newId) })
                extensionsRepository.setIncludes(newId, resolved.map { (include, moduleId) -> include.toDomain(newId, moduleId) })
                resolved.filter { it.second == null }.forEach { unresolved.add(it.first.moduleName) }
            } catch (ex: CancellationException) {
                throw ex
            } catch (ex: Exception) {
                Log.e(TAG, "Can't restore the menu and includes of ${scenarios[index].scenario.name}", ex)
                warnings++
            }
        }

        return SmartImportResult(
            insertedCount = insertedIds.size,
            failureCount = failures,
            reusedModules = plan.reusedModuleNames,
            unresolvedIncludes = unresolved.toList(),
            extensionWarningCount = warnings,
        )
    }

    private class SmartImportResult(
        val insertedCount: Int,
        val failureCount: Int,
        val reusedModules: List<String>,
        val unresolvedIncludes: List<String>,
        val extensionWarningCount: Int,
    )
}

private const val TAG = "BackupRepository"