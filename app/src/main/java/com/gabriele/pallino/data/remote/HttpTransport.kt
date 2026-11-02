package com.gabriele.pallino.data.remote

import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL

data class HttpRequest(val method: String, val url: String, val headers: Map<String, String> = emptyMap(), val body: String? = null)

data class HttpResponse(val status: Int, val body: String)

/**
 * One HTTP exchange, for every remote source (Pallino Cloud, Google AI Studio). The app's goes through
 * [UrlConnectionTransport]; tests answer as the server would.
 */
fun interface HttpTransport {
    /** Sends [request] and waits for the answer; throws [IOException] when the server can't be reached. */
    fun send(request: HttpRequest): HttpResponse
}

/** [HttpTransport] on Android's HttpURLConnection (which, unlike the JDK's, sends PATCH). */
class UrlConnectionTransport(private val timeoutMs: Int = 15_000) : HttpTransport {
    override fun send(request: HttpRequest): HttpResponse {
        val c = URL(request.url).openConnection() as HttpURLConnection
        try {
            c.requestMethod = request.method
            c.connectTimeout = timeoutMs
            c.readTimeout = timeoutMs
            c.useCaches = false
            request.headers.forEach { (k, v) -> c.setRequestProperty(k, v) }
            request.body?.let { body ->
                c.doOutput = true
                c.outputStream.use { it.write(body.toByteArray(Charsets.UTF_8)) }
            }
            val status = c.responseCode
            val stream = if (status >= 400) c.errorStream else c.inputStream
            return HttpResponse(status, stream?.use { it.readBytes().toString(Charsets.UTF_8) }.orEmpty())
        } finally {
            c.disconnect()
        }
    }
}
