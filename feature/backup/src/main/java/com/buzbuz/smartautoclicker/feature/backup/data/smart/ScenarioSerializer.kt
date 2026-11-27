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
package com.buzbuz.smartautoclicker.feature.backup.data.smart

import android.util.Log

import com.buzbuz.smartautoclicker.core.base.extensions.getBoolean
import com.buzbuz.smartautoclicker.core.base.extensions.getDouble
import com.buzbuz.smartautoclicker.core.base.extensions.getInt
import com.buzbuz.smartautoclicker.core.base.extensions.getJsonArray
import com.buzbuz.smartautoclicker.core.base.extensions.getJsonObject
import com.buzbuz.smartautoclicker.core.base.extensions.getString
import com.buzbuz.smartautoclicker.core.database.serialization.DeserializerFactory
import com.buzbuz.smartautoclicker.core.domain.model.extensions.MenuItemType
import com.buzbuz.smartautoclicker.feature.backup.data.base.ScenarioBackupSerializer

import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.encodeToStream
import kotlinx.serialization.json.jsonObject

import java.io.InputStream
import java.io.OutputStream

/**
 * Serializer/Deserializer for database scenarios (json).
 * It (tries to) handles the compatibility by deserializing manually if the version isn't the same.
 */
@OptIn(ExperimentalSerializationApi::class)
internal class ScenarioSerializer : ScenarioBackupSerializer<ScenarioBackup> {

    private val json = Json { ignoreUnknownKeys = true }

    /**
     * Serialize a scenario.
     *
     * @param scenarioBackup the scenario to serialize.
     * @param outputStream the stream to serialize into.
     */
    override fun serialize(scenarioBackup: ScenarioBackup, outputStream: OutputStream) =
        Json.encodeToStream(scenarioBackup, outputStream)

    /**
     * Deserialize a scenario.
     * Depending of the detected version, either kotlin or compat serialization will be used.
     *
     * @param jsonStream the stream to deserialize from.
     *
     * @return the scenario backup deserialized from the json.
     */
    override fun deserialize(jsonStream: InputStream): ScenarioBackup? {
        Log.d(TAG, "Deserializing smart scenario")

        val jsonBackup = json.parseToJsonElement(jsonStream.readBytes().toString(Charsets.UTF_8)).jsonObject
        val version = jsonBackup.getInt("version", true) ?: -1

        val scenario = jsonBackup.getJsonObject("scenario", true)?.let { scenario ->
            DeserializerFactory.create(version)?.deserializeCompleteScenario(scenario)
        }
        if (scenario == null) {
            Log.w(TAG, "Can't deserialize scenario.")
            return null
        }

        return ScenarioBackup(
            version = version,
            screenWidth = jsonBackup.getInt("screenWidth") ?: 0,
            screenHeight = jsonBackup.getInt("screenHeight") ?: 0,
            scenario = scenario,
            menu = jsonBackup.readMenu(),
            includes = jsonBackup.readIncludes(),
        )
    }
}

/**
 * Reads the optional `menu` array of the outer backup object.
 * Never fails: a missing or malformed array gives an empty list, a malformed or unknown-typed item is skipped.
 */
internal fun JsonObject.readMenu(): List<BackupMenuItem> =
    readObjects("menu").mapNotNull { jsonItem ->
        try {
            val type = jsonItem.getString("type")
            if (type == null || MenuItemType.entries.none { it.name == type }) {
                Log.w(TAG, "Skipping menu item, unknown type $type")
                return@mapNotNull null
            }

            BackupMenuItem(
                counterName = jsonItem.getString("counterName") ?: return@mapNotNull null,
                position = jsonItem.getInt("position") ?: 0,
                label = jsonItem.getString("label") ?: "",
                type = type,
                options = jsonItem.readObjects("options").mapNotNull { jsonOption ->
                    BackupMenuOption(
                        label = jsonOption.getString("label") ?: "",
                        value = jsonOption.getDouble("value") ?: return@mapNotNull null,
                    )
                },
                min = jsonItem.getDouble("min"),
                max = jsonItem.getDouble("max"),
            )
        } catch (ex: RuntimeException) {
            Log.w(TAG, "Skipping malformed menu item", ex)
            null
        }
    }

/**
 * Reads the optional `includes` array of the outer backup object.
 * Never fails: a missing or malformed array gives an empty list, a malformed item is skipped.
 */
internal fun JsonObject.readIncludes(): List<BackupInclude> =
    readObjects("includes").mapNotNull { jsonInclude ->
        try {
            BackupInclude(
                moduleName = jsonInclude.getString("moduleName") ?: return@mapNotNull null,
                position = jsonInclude.getInt("position") ?: 0,
                callCounter = jsonInclude.getString("callCounter"),
                pauseHost = jsonInclude.getBoolean("pauseHost") ?: true,
                loadWhenCounter = jsonInclude.getString("loadWhenCounter"),
                loadWhenValue = jsonInclude.getDouble("loadWhenValue"),
            )
        } catch (ex: RuntimeException) {
            Log.w(TAG, "Skipping malformed include", ex)
            null
        }
    }

/** @return the object elements of the array at [key], or an empty list if it is missing or not an array. */
private fun JsonObject.readObjects(key: String): List<JsonObject> =
    try {
        getJsonArray(key)?.mapNotNull { it.getJsonObject() } ?: emptyList()
    } catch (ex: RuntimeException) {
        Log.w(TAG, "Malformed $key array", ex)
        emptyList()
    }

/** Tag for logs. */
private const val TAG = "ScenarioDeserializer"