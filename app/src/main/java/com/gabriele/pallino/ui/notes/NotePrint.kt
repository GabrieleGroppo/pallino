package com.gabriele.pallino.ui.notes

import android.annotation.SuppressLint
import android.print.PrintAttributes
import android.print.PrintManager
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext

/**
 * Prints a note's HTML (noteHtml) with the system's print, where "Save as PDF" makes a PDF of it: an offscreen WebView
 * reads the page, with the app's files as its base so its img/ pictures are there, and hands it to the print once read.
 * No script runs and no link is followed. The WebView is kept until the next print, as the print reads it while the
 * user chooses.
 */
@Composable
fun rememberNotePrinter(): (title: String, html: String) -> Unit {
    val context = LocalContext.current
    val kept = remember { arrayOfNulls<WebView>(1) }
    return remember(context) {
        @SuppressLint("SetJavaScriptEnabled")
        fun print(title: String, html: String) {
            val web = WebView(context)
            kept[0]?.destroy()
            kept[0] = web
            web.settings.javaScriptEnabled = false
            web.settings.allowFileAccess = true
            var printed = false
            web.webViewClient = object : WebViewClient() {
                override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest) = true

                override fun onPageFinished(view: WebView, url: String?) {
                    if (printed) return
                    printed = true
                    val manager = context.getSystemService(PrintManager::class.java) ?: return
                    manager.print(
                        title, view.createPrintDocumentAdapter(title),
                        PrintAttributes.Builder().setMediaSize(PrintAttributes.MediaSize.ISO_A4).build(),
                    )
                }
            }
            web.loadDataWithBaseURL("file://${context.filesDir.path}/", html, "text/html", "utf-8", null)
        }
        ::print
    }
}
