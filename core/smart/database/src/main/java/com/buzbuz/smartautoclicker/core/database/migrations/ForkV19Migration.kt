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
package com.buzbuz.smartautoclicker.core.database.migrations

import androidx.sqlite.db.SupportSQLiteDatabase
import com.buzbuz.smartautoclicker.core.base.migrations.getSQLiteTableReference

/** Normalize the older IntentEntry v19 layout before running upstream migrations. */
internal fun SupportSQLiteDatabase.prepareForkV19ForUpstreamMigration() {
    fun addMissingColumns(table: String, columns: Map<String, String>) {
        val existing = query("PRAGMA table_info(`$table`)").use { cursor ->
            buildSet {
                while (cursor.moveToNext()) add(cursor.getString(cursor.getColumnIndexOrThrow("name")))
            }
        }
        columns.filterKeys { it !in existing }.forEach { (name, definition) ->
            execSQL("ALTER TABLE `$table` ADD COLUMN `$name` $definition")
        }
    }

    addMissingColumns("scenario_table", mapOf("frame_limit" to "INTEGER NOT NULL DEFAULT 0"))
    addMissingColumns("condition_table", mapOf(
        "color_rgba" to "INTEGER",
        "number_counter_comparison_operation" to "TEXT",
        "number_counter_operation_value_type" to "TEXT",
        "number_counter_value" to "REAL",
        "number_counter_value_counter_name" to "TEXT",
        "text_to_detect" to "TEXT",
        "text_alphabet" to "TEXT",
    ))
    execSQL("""
        CREATE TABLE IF NOT EXISTS `counters_table` (
            `counterName` TEXT NOT NULL, `scenarioId` INTEGER NOT NULL, `startingValue` REAL NOT NULL,
            PRIMARY KEY(`counterName`, `scenarioId`),
            FOREIGN KEY(`scenarioId`) REFERENCES `scenario_table`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE
        )
    """.trimIndent())

    execSQL("CREATE INDEX IF NOT EXISTS `index_counters_table_scenarioId` ON `counters_table` (`scenarioId`)")

    // Upstream's intermediate schemas do not contain screenshot_path. Keep the values in a
    // separate table while those migrations run, then restore them in Migration25to26.
    val hasScreenshotPath = query("PRAGMA table_info(`action_table`)").use { cursor ->
        var found = false
        while (cursor.moveToNext()) {
            if (cursor.getString(cursor.getColumnIndexOrThrow("name")) == "screenshot_path") found = true
        }
        found
    }
    if (hasScreenshotPath) {
        execSQL("CREATE TABLE `fork_screenshot_paths` (`id` INTEGER PRIMARY KEY NOT NULL, `path` TEXT)")
        execSQL("INSERT INTO `fork_screenshot_paths` SELECT `id`, `screenshot_path` FROM `action_table`")
        getSQLiteTableReference("action_table").alterTableDropColumn(setOf("screenshot_path"))
    }
}
