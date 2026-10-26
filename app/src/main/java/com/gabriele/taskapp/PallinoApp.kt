package com.gabriele.taskapp

import android.app.Application
import com.gabriele.taskapp.data.AppStore
import com.gabriele.taskapp.data.SqlitePersistence

/** The app process. It holds the data, so every screen (and what runs without one) works on the same store. */
class PallinoApp : Application() {
    val store: AppStore by lazy { AppStore(SqlitePersistence(this)) }
}
