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

import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

/** Add screenshot actions to upstream databases and restore paths from IntentEntry v19. */
object Migration25to26 : Migration(25, 26) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE `action_table` ADD COLUMN `screenshot_path` TEXT")
        val hasSavedPaths = db.query(
            "SELECT 1 FROM sqlite_master WHERE type = 'table' AND name = 'fork_screenshot_paths'"
        ).use { it.moveToFirst() }
        if (hasSavedPaths) {
            db.execSQL("""
                UPDATE `action_table` SET `screenshot_path` = (
                    SELECT `path` FROM `fork_screenshot_paths` WHERE `id` = `action_table`.`id`
                )
            """.trimIndent())
            db.execSQL("DROP TABLE `fork_screenshot_paths`")
        }
    }
}
