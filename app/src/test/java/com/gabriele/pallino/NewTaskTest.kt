package com.gabriele.pallino

import android.app.Application
import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.view.View
import androidx.core.content.pm.ShortcutManagerCompat
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/** The ways into Add for a task from the home screen: the launcher's shortcut, the widget, the action. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class NewTaskTest {
    private val context get() = ApplicationProvider.getApplicationContext<Context>()

    @Test fun otherAppsReachAddThroughTheAction() {
        val intent = Intent(NewTask.ACTION).setPackage(context.packageName)
        val activities = context.packageManager.queryIntentActivities(intent, PackageManager.MATCH_DEFAULT_ONLY)
        assertEquals(listOf(MainActivity::class.java.name), activities.map { it.activityInfo.name })
    }

    @Test fun recentsBringingTheAppBackIsNoNewTask() {
        assertTrue(NewTask.isIn(NewTask.intent(context)))
        assertFalse(NewTask.isIn(NewTask.intent(context).addFlags(Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY)))
        assertFalse(NewTask.isIn(Intent(Intent.ACTION_MAIN)))
        assertFalse(NewTask.isIn(null))
    }

    @Test fun theShortcutOpensAddInTheAppAsItIs() {
        NewTask.publishShortcut(context)
        // set again on the next start: still one
        NewTask.publishShortcut(context)
        val shortcut = ShortcutManagerCompat.getDynamicShortcuts(context).single()
        assertEquals("New task", shortcut.shortLabel)
        assertTrue(NewTask.isIn(shortcut.intent))
        assertEquals(MainActivity::class.java.name, shortcut.intent.component?.className)
        // not clearing the app's task, as a static shortcut does: the open app gets it
        assertEquals(0, shortcut.intent.flags and Intent.FLAG_ACTIVITY_CLEAR_TASK)
        assertTrue(shortcut.intent.flags and Intent.FLAG_ACTIVITY_SINGLE_TOP != 0)
    }

    @Test fun theWidgetOpensAddForATask() {
        val manager = AppWidgetManager.getInstance(context)
        val id = shadowOf(manager).createWidget(NewTaskWidget::class.java, R.layout.widget_new_task)
        val widget = shadowOf(manager).getViewFor(id)
        assertEquals(context.getString(R.string.new_task), widget.contentDescription)
        assertNotNull(PendingIntent.getActivity(context, 0, NewTask.intent(context), PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE))
        widget.findViewById<View>(R.id.widget_new_task).performClick()
        val started = shadowOf(context as Application).nextStartedActivity
        assertTrue(NewTask.isIn(started))
        assertEquals(MainActivity::class.java.name, started.component?.className)
    }
}
