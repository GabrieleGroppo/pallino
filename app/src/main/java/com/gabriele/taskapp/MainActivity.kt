package com.gabriele.taskapp

import android.content.res.Configuration
import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import com.gabriele.taskapp.data.Appearance
import com.gabriele.taskapp.ui.PallinoTheme
import com.gabriele.taskapp.ui.TaskApp

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT),
        )
        super.onCreate(savedInstanceState)
        // the activity is recreated when the phone switches between light and dark, so reading it here is enough
        Appearance.systemDark = (resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES
        setContent {
            PallinoTheme {
                TaskApp()
            }
        }
    }

    override fun onResume() {
        super.onResume()
        // back after midnight: "Today" is the new day
        (application as PallinoApp).store.keepDates()
    }
}
