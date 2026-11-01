package com.gabriele.pallino.ui

import androidx.compose.runtime.compositionLocalOf
import java.time.LocalDate

/**
 * The day the screens count from ("Today", "Overdue"), provided at the root from the app's clock. A screen
 * rendered on its own (a test, a preview) reads the phone's date.
 */
val LocalToday = compositionLocalOf { LocalDate.now() }
