package me.pallino

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.Context
import android.widget.RemoteViews

/**
 * The New task widget: Pallino's icon with a +, which opens the line to write a task on ([NewTask]). Nothing in it changes. The
 * manifest names it by its old name ([com.gabriele.pallino.NewTaskWidget]).
 */
open class NewTaskWidget : AppWidgetProvider() {
    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) {
        val open = PendingIntent.getActivity(
            context, 0, NewTask.intent(context),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val views = RemoteViews(context.packageName, R.layout.widget_new_task)
        views.setOnClickPendingIntent(R.id.widget_new_task, open)
        manager.updateAppWidget(ids, views)
    }
}
