package com.gabriele.pallino.data.diagrams.local

import android.annotation.SuppressLint
import android.content.Context
import android.os.Handler
import android.os.Looper
import android.webkit.JavascriptInterface
import android.webkit.RenderProcessGoneDetail
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebView
import android.webkit.WebViewClient
import com.gabriele.pallino.data.diagrams.DiagramLook
import com.gabriele.pallino.data.diagrams.DiagramRenderer
import com.gabriele.pallino.data.diagrams.DiagramResult
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import org.json.JSONObject
import java.io.ByteArrayInputStream
import java.io.File
import java.util.Base64
import java.util.concurrent.ConcurrentHashMap

/**
 * Draws diagrams with Mermaid (assets/diagrams: mermaid.min.js and render.html, docs/DIAGRAMS.md) in a WebView never
 * shown, one diagram at a time. The page reaches nothing but its own two files: no network, no files of the app, no
 * link followed; Mermaid runs in its strict mode. The WebView is made at the first diagram and let go after a while
 * without any, as it holds a process of its own. The PNGs are kept in [DiagramCache], in the app's cache.
 */
class WebViewDiagramRenderer internal constructor(
    private val context: Context,
    private val cache: DiagramCache,
    /** Pixels per dp of the pictures: the screen's, so they are sharp. */
    private val scale: Float,
) : DiagramRenderer {
    constructor(context: Context) : this(
        context.applicationContext,
        DiagramCache(File(context.cacheDir, "diagrams"), ENGINE),
        context.resources.displayMetrics.density.coerceIn(1f, MAX_SCALE),
    )

    private val lock = Mutex()
    private val main = Handler(Looper.getMainLooper())
    private val answers = ConcurrentHashMap<Int, CompletableDeferred<Answer>>()
    private var nextId = 0
    private var web: WebView? = null
    private var loaded: CompletableDeferred<Boolean>? = null
    private val letGo = Runnable { dropPage() }

    /** What the page said of one diagram. */
    private sealed interface Answer {
        class Png(val base64: String, val width: Int, val height: Int) : Answer
        class Error(val reason: String) : Answer
        /** The page's process ended (killed for memory, or crashed): the diagram may well be drawn next time. */
        data object Gone : Answer
    }

    override fun known(source: String, look: DiagramLook): DiagramResult? = cache.remembered(cache.key(source, look, scale))

    override suspend fun draw(source: String, look: DiagramLook): DiagramResult {
        val key = cache.key(source, look, scale)
        cache.remembered(key)?.let { return it }
        withContext(Dispatchers.IO) { cache.read(key) }?.let { return it }
        return lock.withLock {
            cache.remembered(key) ?: withContext(Dispatchers.IO) { cache.read(key) } ?: drawNow(key, source, look)
        }
    }

    private suspend fun drawNow(key: String, source: String, look: DiagramLook): DiagramResult {
        val answer = withContext(Dispatchers.Main) {
            main.removeCallbacks(letGo)
            try {
                ask(source, look)
            } finally {
                main.postDelayed(letGo, IDLE_MS)
            }
        }
        return when (answer) {
            is Answer.Png -> withContext(Dispatchers.IO) {
                runCatching { cache.write(key, Base64.getDecoder().decode(answer.base64), answer.width, answer.height) }
                    .getOrElse { DiagramResult.Failed("The diagram couldn’t be kept") }
            }
            // the engine read it and said no: so it will say for this text, and is told once
            is Answer.Error -> DiagramResult.Failed(answer.reason).also { cache.remember(key, it) }
            // no WebView, or one that didn't answer: tried again the next time the diagram is shown
            null -> DiagramResult.Failed(UNAVAILABLE)
            // it took the page's process down: not again in this run of the app
            Answer.Gone -> DiagramResult.Failed(TOO_HEAVY).also { cache.remember(key, it) }
        }
    }

    /** On the main thread: [source] handed to the page, and its answer, or null when there is none. */
    private suspend fun ask(source: String, look: DiagramLook): Answer? {
        val page = page() ?: return null
        val id = ++nextId
        val answer = CompletableDeferred<Answer>()
        answers[id] = answer
        try {
            page.evaluateJavascript("draw($id, ${JSONObject.quote(source)}, ${lookJson(look)}, $scale, $MAX_SIDE, $MAX_PIXELS)", null)
            return withTimeoutOrNull(DRAW_MS) { answer.await() } ?: run {
                // stuck on a diagram: a new page for the next one
                dropPage()
                null
            }
        } finally {
            answers.remove(id)
        }
    }

    /** The page, loaded; made now if there is none. Null when this phone has no WebView to make it with. */
    @SuppressLint("SetJavaScriptEnabled", "JavascriptInterface")
    private suspend fun page(): WebView? {
        web?.let { w -> return if (loaded?.await() == true) w else null }
        val done = CompletableDeferred<Boolean>()
        val w = runCatching { WebView(context) }.getOrNull() ?: return null
        w.settings.apply {
            javaScriptEnabled = true
            blockNetworkLoads = true
            allowFileAccess = false
            allowContentAccess = false
            domStorageEnabled = false
            databaseEnabled = false
            setGeolocationEnabled(false)
        }
        w.addJavascriptInterface(Bridge(), "PallinoDiagrams")
        w.webViewClient = object : WebViewClient() {
            override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest) = true

            // its own two files only: anything else a diagram names (an image on the web) is an empty answer
            override fun shouldInterceptRequest(view: WebView, request: WebResourceRequest): WebResourceResponse? =
                if (request.url.toString().startsWith(PAGE_DIR)) null
                else WebResourceResponse("text/plain", "utf-8", ByteArrayInputStream(ByteArray(0)))

            override fun onPageFinished(view: WebView, url: String?) {
                done.complete(true)
            }

            override fun onRenderProcessGone(view: WebView, detail: RenderProcessGoneDetail): Boolean {
                if (view == web) {
                    web = null
                    loaded = null
                }
                done.complete(false)
                answers.values.forEach { it.complete(Answer.Gone) }
                view.destroy()
                // handled: the app goes on, without this page
                return true
            }
        }
        // a size to lay the page out in, as it is never on a screen
        w.layout(0, 0, LAYOUT_PX, LAYOUT_PX)
        web = w
        loaded = done
        w.loadUrl("${PAGE_DIR}render.html")
        val ok = withTimeoutOrNull(LOAD_MS) { done.await() } == true
        if (!ok) dropPage()
        return if (ok) w else null
    }

    /** On the main thread: the WebView let go, and its process with it. */
    private fun dropPage() {
        val w = web ?: return
        web = null
        loaded?.complete(false)
        loaded = null
        w.destroy()
    }

    /** What the page calls, on a thread of the WebView's. */
    private inner class Bridge {
        @JavascriptInterface
        fun drawn(id: Int, png: String, width: Int, height: Int) {
            answers[id]?.complete(Answer.Png(png, width, height))
        }

        @JavascriptInterface
        fun failed(id: Int, reason: String) {
            answers[id]?.complete(Answer.Error(reason.take(300)))
        }
    }

    companion object {
        /** What the pictures depend on besides the text and the look: changed with mermaid.min.js or render.html. */
        const val ENGINE = "mermaid-11.17.2/1"
        private const val PAGE_DIR = "file:///android_asset/diagrams/"
        private const val MAX_SCALE = 3f
        /** At most this many pixels on a side, and in all: a huge diagram is drawn less sharp, never too big to show. */
        private const val MAX_SIDE = 4096
        private const val MAX_PIXELS = 12_000_000
        private const val LAYOUT_PX = 1080
        private const val LOAD_MS = 15_000L
        private const val DRAW_MS = 15_000L
        private const val IDLE_MS = 30_000L
        const val UNAVAILABLE = "Diagrams can’t be drawn right now"
        const val TOO_HEAVY = "Too big to draw on this phone"

        private fun hex(argb: Int) = "#%06x".format(argb and 0xFFFFFF)

        internal fun lookJson(look: DiagramLook) =
            JSONObject().put("ink", hex(look.ink)).put("fill", hex(look.fill)).put("paper", hex(look.paper)).put("accent", hex(look.accent)).toString()
    }
}
