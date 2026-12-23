package me.pallino.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext

/** Which Pallino this is: "0.30.0", with "+build.123" on an APK built by CI. */
@Composable
internal fun appVersion(): String {
    val context = LocalContext.current
    return remember(context) { runCatching { context.packageManager.getPackageInfo(context.packageName, 0).versionName }.getOrNull().orEmpty() }
}
