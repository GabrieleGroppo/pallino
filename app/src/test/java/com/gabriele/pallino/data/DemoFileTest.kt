package com.gabriele.pallino.data

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

/**
 * demo/pallino-demo.json, the file to import for a demo, is the tests' sample data (DemoData.kt). After changing
 * that, write the file again with: WRITE_DEMO=1 ./gradlew testDebugUnitTest --tests '*DemoFileTest*'
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class DemoFileTest {
    private val file = File("../demo/pallino-demo.json")
    private val context: Context get() = ApplicationProvider.getApplicationContext()

    @Test
    fun theDemoFileIsTheSampleData() {
        if (System.getenv("WRITE_DEMO") == "1") file.writeText(Backup.write(demoStore(), relativeDates = true, withSettings = false) + "\n")
        val demo = Backup.read(file.readText())
        assertNull(demo.settings) // importing it keeps the user and the preferences
        assertEquals(demoSpaces(), demo.spaces)
        assertEquals(demoProjects(), demo.projects)
        assertEquals(demoPlaces(), demo.places)
        assertEquals(demoNotes(), demo.notes)
        assertEquals(demoTasks(), demo.tasks) // days count from the day it's read
    }

    @Test
    fun importingTheDemoKeepsTheUserAndToday() {
        val s = AppStore(testPersistence(context))
        s.completeOnboarding("Ada", "")
        s.reminderLead = 10
        val d = Backup.read(file.readText())
        s.replaceAll(d.tasks, d.notes, d.settings, d.spaces, d.projects, d.places)
        assertEquals("Ada", s.firstName)
        assertEquals(10, s.reminderLead)
        assertEquals(listOf("University", "Personal", "Rotaract"), Spaces.map { it.name })
        assertEquals(demoTasks().size, s.tasks.size)
        assertEquals(inDays(0), s.task(tid(1))!!.day) // "today" in the demo is today
        val reopened = AppStore(testPersistence(context))
        assertEquals(demoTasks().size, reopened.tasks.size)
        assertEquals("Ada", reopened.firstName)
    }
}
