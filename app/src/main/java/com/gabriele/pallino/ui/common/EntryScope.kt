package com.gabriele.pallino.ui.common

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.ViewModelStoreOwner
import androidx.lifecycle.viewmodel.compose.LocalViewModelStoreOwner
import androidx.lifecycle.viewmodel.compose.viewModel

/** The ViewModels of the pages open now (a note's, a task's), each in its own store, kept while the activity is recreated. */
class EntryStores : ViewModel() {
    private val stores = mutableMapOf<String, ViewModelStore>()

    fun store(key: String): ViewModelStore = stores.getOrPut(key) { ViewModelStore() }

    fun clear(key: String) {
        stores.remove(key)?.clear()
    }

    override fun onCleared() {
        stores.values.forEach { it.clear() }
        stores.clear()
    }
}

/**
 * Gives the page [key] (a note, a task) ViewModels of its own: they live while the page is shown, across a change of
 * theme or rotation, and are cleared when the page is left, so a page opened again starts fresh.
 */
@Composable
fun EntryScope(key: String, content: @Composable () -> Unit) {
    val stores: EntryStores = viewModel()
    val activity = LocalContext.current.findActivity()
    val owner = remember(key) { object : ViewModelStoreOwner { override val viewModelStore = stores.store(key) } }
    DisposableEffect(key) {
        onDispose { if (activity?.isChangingConfigurations != true) stores.clear(key) }
    }
    CompositionLocalProvider(LocalViewModelStoreOwner provides owner, content = content)
}

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}
