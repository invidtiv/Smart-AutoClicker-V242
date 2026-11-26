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
package com.buzbuz.smartautoclicker

import android.content.Intent
import android.util.Log

/** Prefix of the PLAY_SCENARIO extras carrying a counter start value: `opt.<counterName>`. */
internal const val OPTION_EXTRA_PREFIX = "opt."

private const val TAG = "ScenarioOptionExtras"

/** Counter start values carried by a PLAY_SCENARIO intent, keyed by counter name (prefix removed). */
internal fun Intent.readOptionValues(): Map<String, Double> {
    val result = mutableMapOf<String, Double>()

    try {
        val bundle = extras ?: return emptyMap()

        for (key in bundle.keySet()) {
            if (!key.startsWith(OPTION_EXTRA_PREFIX)) continue

            try {
                val name = key.removePrefix(OPTION_EXTRA_PREFIX)
                @Suppress("DEPRECATION")
                val value = when (val raw = bundle.get(key)) {
                    is Number -> raw.toDouble()
                    is Boolean -> if (raw) 1.0 else 0.0
                    is String -> raw.trim().toDoubleOrNull()
                    else -> null
                }

                if (name.isEmpty() || value == null || !value.isFinite()) {
                    Log.w(TAG, "Ignoring option extra '$key': not a counter name with a finite numeric value")
                    continue
                }

                result[name] = value
            } catch (ex: Exception) {
                // One unreadable extra must not discard the valid ones.
                Log.w(TAG, "Can't read option extra '$key', ignoring it", ex)
            }
        }
    } catch (ex: Exception) {
        // Malformed or unparcelable extras must never break the play request.
        Log.w(TAG, "Can't read option extras, ignoring them", ex)
        return emptyMap()
    }

    return result
}
