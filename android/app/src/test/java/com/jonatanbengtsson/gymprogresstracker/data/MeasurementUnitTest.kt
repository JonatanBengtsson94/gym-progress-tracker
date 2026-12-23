package com.jonatanbengtsson.gymprogresstracker.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class MeasurementUnitTest {

    @Test
    fun `grams are shown as kg and millimeters as cm, without trailing zeros`() {
        assertEquals("82.5", MeasurementUnit.Kilograms.format(82500))
        assertEquals("100", MeasurementUnit.Kilograms.format(100000))
        assertEquals("38.5", MeasurementUnit.Centimeters.format(385))
        assertEquals("120", MeasurementUnit.Centimeters.format(1200))
    }

    @Test
    fun `typed kg and cm are stored as grams and millimeters`() {
        assertEquals(82500, MeasurementUnit.Kilograms.parse("82.5"))
        assertEquals(82500, MeasurementUnit.Kilograms.parse("82,50"))
        assertEquals(385, MeasurementUnit.Centimeters.parse("38,5"))
        assertEquals(1200, MeasurementUnit.Centimeters.parse("120."))
    }

    @Test
    fun `text without a number is no value`() {
        assertNull(MeasurementUnit.Centimeters.parse(""))
        assertNull(MeasurementUnit.Centimeters.parse(","))
    }
}
