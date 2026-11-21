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
 * [SpaceEvents] on GET /v1/events of Pallino Cloud: one `event: changed` when the stream opens and one after every
 * change to the account, heartbeats in between. Opened with the session's token (renewed if needed); the server ends the
 * stream when the token does, and the flow ends with it.
 */
internal class SseSpaceEvents(
    private val session: CloudSession,
    private val stream: EventStream,
    private val io: CoroutineDispatcher = Dispatchers.IO,
) : SpaceEvents {
    override fun events(): Flow<SpaceEvent> = callbackFlow {
        val opened = session.authorized { server, token -> open(server, token) }
        if (opened is CloudResult.Failed) {
            send(SpaceEvent.Lost(opened.error))
            close()
            return@callbackFlow
        }
        val events = (opened as CloudResult.Ok).value
        launch(io) {
            var changed = false
            var revision: Long? = null
            try {
                while (true) {
                    val line = events.readLine()
                    if (line == null || line.isEmpty()) {
                        if (changed) send(revision?.let(SpaceEvent::RevisionChanged) ?: SpaceEvent.Changed)
                        changed = false
                        revision = null
                        if (line == null) break
                    } else if (line.trim() == "event: changed") changed = true
                    else if (line.startsWith("data:")) revision = Regex("\"revision\"\\s*:\\s*(\\d+)").find(line)?.groupValues?.get(1)?.toLongOrNull()
                }
            } catch (_: IOException) {
                if (changed) trySend(revision?.let(SpaceEvent::RevisionChanged) ?: SpaceEvent.Changed)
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
