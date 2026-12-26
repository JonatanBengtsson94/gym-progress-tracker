package com.jonatanbengtsson.liftnotes.data

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Test
import kotlin.uuid.Uuid

class BuiltInExercisesTest {

    @Test
    fun `the built-in exercises are the backend's global ones`() {
        val names = JSONObject(contract("global_exercises.json")).getJSONArray("exercise_names")

        assertEquals(List(names.length()) { names.getString(it) }, builtInExercises.map { it.name })
    }

    @Test
    fun `their ids are unique and stay the same`() {
        assertEquals(builtInExercises.size, builtInExercises.map { it.id }.toSet().size)
        assertEquals(Uuid.parse("dc7e574e-f03d-3955-840a-8b86d9a15395"), builtInExercises.single { it.name == "Squat (Barbell)" }.id)
    }
}
