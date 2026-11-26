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
import android.os.Build

import androidx.test.ext.junit.runners.AndroidJUnit4

import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
@Config(sdk = [Build.VERSION_CODES.Q])
class ScenarioOptionExtrasTests {

    @Test
    fun no_extras_gives_empty_map() {
        assertEquals(emptyMap<String, Double>(), Intent().readOptionValues())
    }

    @Test
    fun float_extra_is_read() {
        val intent = Intent().putExtra("opt.ads", 1f)
        assertEquals(mapOf("ads" to 1.0), intent.readOptionValues())
    }

    @Test
    fun int_long_double_extras_are_read() {
        val intent = Intent().putExtra("opt.a", 3).putExtra("opt.b", 4L).putExtra("opt.c", 2.5)
        assertEquals(mapOf("a" to 3.0, "b" to 4.0, "c" to 2.5), intent.readOptionValues())
    }

    @Test
    fun boolean_extra_maps_to_one_or_zero() {
        val intent = Intent().putExtra("opt.on", true).putExtra("opt.off", false)
        assertEquals(mapOf("on" to 1.0, "off" to 0.0), intent.readOptionValues())
    }

    @Test
    fun numeric_string_extra_is_parsed() {
        val intent = Intent().putExtra("opt.n", "20")
        assertEquals(mapOf("n" to 20.0), intent.readOptionValues())
    }

    @Test
    fun non_numeric_string_is_ignored() {
        val intent = Intent().putExtra("opt.x", "hello")
        assertEquals(emptyMap<String, Double>(), intent.readOptionValues())
    }

    @Test
    fun non_finite_value_is_ignored() {
        val intent = Intent().putExtra("opt.x", Float.NaN).putExtra("opt.y", "Infinity")
        assertEquals(emptyMap<String, Double>(), intent.readOptionValues())
    }

    @Test
    fun extras_without_prefix_are_ignored() {
        val intent = Intent().putExtra("ads", 1f).putExtra("option.ads", 1f)
        assertEquals(emptyMap<String, Double>(), intent.readOptionValues())
    }

    @Test
    fun empty_name_after_prefix_is_ignored() {
        val intent = Intent().putExtra("opt.", 1f)
        assertEquals(emptyMap<String, Double>(), intent.readOptionValues())
    }

    @Test
    fun valid_extras_survive_invalid_ones() {
        val intent = Intent().putExtra("opt.a", 1f).putExtra("opt.x", "hello").putExtra("opt.b", 2)
        assertEquals(mapOf("a" to 1.0, "b" to 2.0), intent.readOptionValues())
    }

    @Test
    fun dotted_counter_name_is_kept() {
        val intent = Intent().putExtra("opt.opt.building", 3f)
        assertEquals(mapOf("opt.building" to 3.0), intent.readOptionValues())
    }
}
