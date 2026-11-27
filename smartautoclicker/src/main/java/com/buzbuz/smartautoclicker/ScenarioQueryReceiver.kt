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
package com.buzbuz.smartautoclicker

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log

import com.buzbuz.smartautoclicker.core.domain.IRepository
import com.buzbuz.smartautoclicker.core.domain.ScenarioExtensionsRepository
import com.buzbuz.smartautoclicker.core.dumb.domain.IDumbRepository
import com.buzbuz.smartautoclicker.core.dumb.engine.DumbEngine
import com.buzbuz.smartautoclicker.core.processing.domain.SmartProcessingRepository
import com.buzbuz.smartautoclicker.core.common.accessibility.domain.LocalAccessibilityServiceConnection

import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

import org.json.JSONArray
import org.json.JSONObject
import javax.inject.Inject

/**
 * Read-only ADB query interface for the stored scenarios and the current automation status.
 *
 * These are ordered broadcasts: the JSON answer is returned as the broadcast result data (printed by
 * `am broadcast` as `Broadcast completed: result=0, data="..."`) and also logged under the tag [TAG]
 * (readable with `adb logcat -s ScenarioQueryReceiver`).
 *
 * List every stored scenario (works whether or not a scenario is loaded):
 * ```
 * adb shell am broadcast -a com.buzbuz.smartautoclicker.action.LIST_SCENARIOS -p <package>
 * ```
 *
 * Report the current status (service running, loaded scenario, detecting):
 * ```
 * adb shell am broadcast -a com.buzbuz.smartautoclicker.action.GET_STATUS -p <package>
 * ```
 */
@AndroidEntryPoint
class ScenarioQueryReceiver : BroadcastReceiver() {

    companion object {
        const val ACTION_LIST_SCENARIOS = "com.buzbuz.smartautoclicker.action.LIST_SCENARIOS"
        const val ACTION_GET_STATUS = "com.buzbuz.smartautoclicker.action.GET_STATUS"
    }

    @Inject lateinit var smartRepository: IRepository
    @Inject lateinit var extensionsRepository: ScenarioExtensionsRepository
    @Inject lateinit var dumbRepository: IDumbRepository
    @Inject lateinit var smartProcessingRepository: SmartProcessingRepository
    @Inject lateinit var localServiceConnection: LocalAccessibilityServiceConnection
    @Inject lateinit var dumbEngine: DumbEngine

    override fun onReceive(context: Context, intent: Intent?) {
        // Fields are injected by Hilt before this method runs (bytecode transformation of @AndroidEntryPoint).
        val action = intent?.action
        if (action != ACTION_LIST_SCENARIOS && action != ACTION_GET_STATUS) return

        // The answer requires a database read, so finish the broadcast asynchronously.
        val pendingResult = goAsync()
        val scope = CoroutineScope(Dispatchers.IO + SupervisorJob())
        scope.launch {
            val response = try {
                when (action) {
                    ACTION_LIST_SCENARIOS -> buildScenarioList()
                    else -> buildStatus()
                }
            } catch (t: Throwable) {
                Log.e(TAG, "Failed to answer $action", t)
                JSONObject().put("error", t.message ?: t.javaClass.simpleName).toString()
            }

            Log.i(TAG, "$action -> $response")
            pendingResult.setResultCode(0)
            pendingResult.setResultData(response)
            pendingResult.finish()
            scope.cancel()
        }
    }

    /** Build the JSON list of every stored Smart and Dumb scenario. */
    private suspend fun buildScenarioList(): String {
        val smartScenarios = withTimeoutOrNull(QUERY_TIMEOUT_MS) { smartRepository.scenarios.first() } ?: emptyList()
        val dumbScenarios = withTimeoutOrNull(QUERY_TIMEOUT_MS) { dumbRepository.dumbScenarios.first() } ?: emptyList()

        val scenarios = JSONArray()
        smartScenarios.forEach { scenario ->
            val scenarioJson = JSONObject()
                .put("id", scenario.id.databaseId)
                .put("name", scenario.name)
                .put("type", "smart")

            // A failure reading the menu and includes of one scenario must not break the whole answer
            val extensions = try {
                buildScenarioExtensionsJson(
                    menu = extensionsRepository.getMenuItems(scenario.id.databaseId),
                    includes = extensionsRepository.getIncludes(scenario.id.databaseId),
                    counters = smartRepository.getCounters(scenario.id.databaseId),
                )
            } catch (ex: CancellationException) {
                throw ex
            } catch (ex: Exception) {
                Log.e(TAG, "Can't read the menu and includes of scenario ${scenario.id.databaseId}", ex)
                JSONObject().put("menu", JSONArray()).put("includes", JSONArray())
            }

            scenarioJson
                .put("menu", extensions.getJSONArray("menu"))
                .put("includes", extensions.getJSONArray("includes"))
            scenarios.put(scenarioJson)
        }
        dumbScenarios.forEach { scenario ->
            scenarios.put(
                JSONObject()
                    .put("id", scenario.id.databaseId)
                    .put("name", scenario.name)
                    .put("type", "dumb")
            )
        }

        return JSONObject()
            .put("count", scenarios.length())
            .put("scenarios", scenarios)
            .toString()
    }

    /** Build the JSON status of the currently loaded Smart or Dumb scenario, if any. */
    private suspend fun buildStatus(): String {
        val smartId = smartProcessingRepository.scenarioId.value?.databaseId
        val dumbId = withTimeoutOrNull(QUERY_TIMEOUT_MS) { dumbEngine.dumbScenario.first() }?.id?.databaseId

        val loadedId: Long?
        val loadedType: String?
        val loadedName: String?
        val detecting: Boolean
        when {
            smartId != null -> {
                loadedId = smartId
                loadedType = "smart"
                loadedName = smartRepository.getScenario(smartId)?.name
                detecting = smartProcessingRepository.isRunning()
            }
            dumbId != null -> {
                loadedId = dumbId
                loadedType = "dumb"
                loadedName = dumbRepository.getDumbScenario(dumbId)?.name
                detecting = dumbEngine.isRunning.value
            }
            else -> {
                loadedId = null
                loadedType = null
                loadedName = null
                detecting = false
            }
        }

        return JSONObject()
            .put("serviceRunning", localServiceConnection.isServiceStarted())
            .put("scenarioLoaded", loadedId != null)
            .put("scenarioId", loadedId ?: JSONObject.NULL)
            .put("scenarioName", loadedName ?: JSONObject.NULL)
            .put("scenarioType", loadedType ?: JSONObject.NULL)
            .put("detecting", detecting)
            .toString()
    }
}

private const val TAG = "ScenarioQueryReceiver"
private const val QUERY_TIMEOUT_MS = 5_000L
