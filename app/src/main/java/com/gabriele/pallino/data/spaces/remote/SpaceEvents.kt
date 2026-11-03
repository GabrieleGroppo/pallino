package com.gabriele.pallino.data.spaces.remote

import com.gabriele.pallino.data.account.CloudError
import com.gabriele.pallino.data.account.CloudResult
import com.gabriele.pallino.data.account.remote.CloudSession
import com.gabriele.pallino.data.remote.EventStream
import com.gabriele.pallino.data.remote.HttpRequest
import com.gabriele.pallino.data.remote.OpenStream
import com.gabriele.pallino.data.spaces.SpaceEvent
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.IOException

/**
 * GET /v1/events of Pallino Cloud: one `event: changed` when the stream opens and one after every change to the
 * account's spaces, heartbeats in between. Opened with the session's token (renewed if needed); the server ends the
 * stream when the token does, and the flow ends with it.
 */
internal class SpaceEvents(
    private val session: CloudSession,
    private val stream: EventStream,
    private val io: CoroutineDispatcher = Dispatchers.IO,
) {
    fun events(): Flow<SpaceEvent> = callbackFlow {
        val opened = session.authorized { server, token -> open(server, token) }
        if (opened is CloudResult.Failed) {
            send(SpaceEvent.Lost(opened.error))
            close()
            return@callbackFlow
        }
        val events = (opened as CloudResult.Ok).value
        launch(io) {
            try {
                while (true) {
                    val line = events.readLine() ?: break
                    if (line.trim() == "event: changed") send(SpaceEvent.Changed)
                }
            } catch (_: IOException) {
                trySend(SpaceEvent.Lost(CloudError.Unreachable))
            }
            channel.close()
        }
        // closing the connection is what unblocks a read in progress
        awaitClose { events.close() }
    }

    private suspend fun open(server: String, token: String): CloudResult<OpenStream> = withContext(io) {
        val request = HttpRequest("GET", server.trimEnd('/') + "/v1/events", mapOf("Accept" to "text/event-stream", "Authorization" to "Bearer $token"))
        val opened = try {
            stream.open(request)
        } catch (_: IOException) {
            return@withContext CloudResult.Failed(CloudError.Unreachable)
        } catch (_: IllegalArgumentException) {
            return@withContext CloudResult.Failed(CloudError.Unreachable)
        }
        when (opened.status) {
            in 200..299 -> CloudResult.Ok(opened)
            else -> {
                opened.close()
                CloudResult.Failed(
                    when (opened.status) {
                        401 -> CloudError.SessionEnded
                        429 -> CloudError.TooManyAttempts
                        else -> CloudError.Rejected("The server answered ${opened.status}")
                    },
                )
            }
        }
    }
}
