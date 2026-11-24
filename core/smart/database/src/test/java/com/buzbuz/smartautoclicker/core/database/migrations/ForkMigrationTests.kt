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

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.os.Build
import androidx.room.testing.MigrationTestHelper
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.buzbuz.smartautoclicker.core.database.ClickDatabase
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
@Config(sdk = [Build.VERSION_CODES.Q])
class ForkMigrationTests {
    @get:Rule
    val helper = MigrationTestHelper(InstrumentationRegistry.getInstrumentation(), ClickDatabase::class.java)

    @Test
    fun forkV19To26_keepsScenarioAndScreenshotPath() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val path = context.getDatabasePath("fork-migration-test")
        path.parentFile!!.mkdirs()
        context.deleteDatabase(path.name)
        SQLiteDatabase.openOrCreateDatabase(path, null).use { db ->
            val schema = JSONObject(javaClass.getResource("/intententry-v19.json")!!.readText())
                .getJSONObject("database").getJSONArray("entities")
            for (i in 0 until schema.length()) {
                val entity = schema.getJSONObject(i)
                db.execSQL(entity.getString("createSql").replace("\${TABLE_NAME}", entity.getString("tableName")))
                val indices = entity.optJSONArray("indices") ?: org.json.JSONArray()
                for (j in 0 until indices.length()) {
                    db.execSQL(indices.getJSONObject(j).getString("createSql")
                        .replace("\${TABLE_NAME}", entity.getString("tableName")))
                }
            }
            db.execSQL("INSERT INTO scenario_table (id, name, detection_quality) VALUES (1, 'ADB scenario', 1000)")
            db.execSQL("INSERT INTO event_table (id, scenario_id, name, operator, priority, type) VALUES (1, 1, 'event', 1, 0, 'IMAGE_EVENT')")
            db.execSQL("INSERT INTO action_table (id, eventId, priority, name, type, screenshot_path) VALUES (1, 1, 0, 'capture', 'SCREENSHOT', 'captures/vault')")
            db.execSQL("INSERT INTO action_table (id, eventId, priority, name, type, clickPositionType, x, y, pressDuration) VALUES (2, 1, 1, 'tap', 'CLICK', 'USER_SELECTED', 120, 240, 20)")
            db.execSQL("INSERT INTO action_table (id, eventId, priority, name, type, counter_name, counter_operation, counter_operation_value_type, counter_operation_value) VALUES (3, 1, 2, 'count', 'CHANGE_COUNTER', 'runs', 'ADD', 'NUMBER', 1)")
            db.version = 19
        }
        helper.runMigrationsAndValidate(path.path, 26, true,
            Migration19to20, Migration21to22, Migration23to24, Migration24to25, Migration25to26,
        ).use { db ->
            db.query("SELECT name FROM scenario_table WHERE id = 1").use {
                assertTrue(it.moveToFirst())
                assertEquals("ADB scenario", it.getString(0))
            }
            db.query("SELECT type, screenshot_path FROM action_table WHERE id = 1").use {
                assertTrue(it.moveToFirst())
                assertEquals("SCREENSHOT", it.getString(0))
                assertEquals("captures/vault", it.getString(1))
            }
            db.query("SELECT COUNT(*) FROM gesture_finger_table WHERE action_id = 2").use {
                assertTrue(it.moveToFirst())
                assertEquals(1, it.getInt(0))
            }
            db.query("SELECT counterName FROM counters_table WHERE scenarioId = 1").use {
                assertTrue(it.moveToFirst())
                assertEquals("runs", it.getString(0))
            }
        }
    }

    @Test
    fun upstreamV25To26_addsScreenshotColumn() {
        val path = ApplicationProvider.getApplicationContext<Context>().getDatabasePath("upstream-migration-test").path
        helper.createDatabase(path, 25).close()
        helper.runMigrationsAndValidate(path, 26, true, Migration25to26).close()
    }
}
