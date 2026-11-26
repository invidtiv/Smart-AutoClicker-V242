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
package com.buzbuz.smartautoclicker.core.common.accessibility.domain

import android.content.Intent
import com.buzbuz.smartautoclicker.core.domain.model.scenario.Scenario
import com.buzbuz.smartautoclicker.core.dumb.domain.model.DumbScenario

interface LocalAccessibilityService {

    fun startDumbScenario(dumbScenario: DumbScenario)
    fun startSmartScenario(resultCode: Int, data: Intent, scenario: Scenario)
    /** Start the detection/execution of the loaded scenario, as if the play button of the floating menu was pressed. */
    fun startDetection(optionValues: Map<String, Double> = emptyMap())
    /** Stop the detection/execution of the loaded scenario, keeping the overlay loaded (pause button behaviour). */
    fun stopDetection()
    fun stopScenario()
    fun release()

}