package com.gabriele.pallino.data.spaces

import com.gabriele.pallino.data.account.CloudError
import com.gabriele.pallino.data.account.CloudProfile
import com.gabriele.pallino.data.account.MemoryVault
import com.gabriele.pallino.data.account.MovingClock
import com.gabriele.pallino.data.account.local.SavedSession
import com.gabriele.pallino.data.account.remote.HttpCloudApi
import com.gabriele.pallino.data.account.remote.VaultCloudSession
import com.gabriele.pallino.data.remote.CloudHttp
import com.gabriele.pallino.data.remote.EventStream
import com.gabriele.pallino.data.remote.HttpRequest
import com.gabriele.pallino.data.remote.HttpResponse
import com.gabriele.pallino.data.remote.OpenStream
import com.gabriele.pallino.data.spaces.remote.SpaceEvents
import com.gabriele.pallino.data.spaces.remote.SseSpaceEvents
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Test
import java.io.IOException
import java.time.Instant

/** GET /v1/events read line by line, with the session's token. */
class SpaceEventsTest {
    private val clock = MovingClock(Instant.parse("2026-11-03T10:00:00Z"))
    private val far = Instant.parse("2027-01-01T00:00:00Z")
    private val vault = MemoryVault(SavedSession("http://10.0.2.2:8080", CloudProfile("ada@example.com", "Ada", "L"), "a1", far, "r1", far))

    /** Answers the stream with [lines] (then a lost connection when [lose]) to token [valid]; 401 to any other. */
    private class Stream(val lines: List<String>, val lose: Boolean = false, var valid: String = "a1") : EventStream {
        val tokens = mutableListOf<String>()
        override fun open(request: HttpRequest): OpenStream {
            val token = request.headers.getValue("Authorization").removePrefix("Bearer ")
            tokens += token
            val left = ArrayDeque(lines)
            return object : OpenStream {
                override val status = if (token == valid) 200 else 401
                override val errorBody = ""
                override fun readLine(): String? = left.removeFirstOrNull() ?: if (lose) throw IOException("reset") else null
                override fun close() = Unit
            }
        }
    }

    private fun events(stream: Stream): SpaceEvents {
        // the refresh answers a2/r2, as pallino-cloud would
        val http = CloudHttp({ _: HttpRequest ->
            HttpResponse(200, """{"access_token":"a2","refresh_token":"r2","token_type":"Bearer","expires_at":"$far","refresh_expires_at":"$far"}""")
        }, Dispatchers.Unconfined)
        return SseSpaceEvents(VaultCloudSession(HttpCloudApi(http), vault, clock), stream, Dispatchers.Unconfined)
    }

    @Test fun eachChangedEventIsOneSignalAndHeartbeatsAreNot() = runBlocking {
        val stream = Stream(listOf("event: changed", "data: {}", "", ": heartbeat", "", "event: changed", "data: {}", ""))
        assertEquals(listOf(SpaceEvent.Changed, SpaceEvent.Changed), events(stream).events().toList())
        assertEquals(listOf("a1"), stream.tokens)
    }

    @Test fun aRefusedTokenIsRenewedAndTheStreamOpenedAgain() = runBlocking {
        val stream = Stream(listOf("event: changed"), valid = "a2")
        assertEquals(listOf(SpaceEvent.Changed), events(stream).events().toList())
        assertEquals(listOf("a1", "a2"), stream.tokens)
    }

    @Test fun aLostConnectionIsSaid() = runBlocking {
        val stream = Stream(listOf("event: changed"), lose = true)
        assertEquals(listOf(SpaceEvent.Changed, SpaceEvent.Lost(CloudError.Unreachable)), events(stream).events().toList())
    }
    @Test fun revisionIsReadFromDataAndHeartbeatsDoNotRepeatIt() = runBlocking {
        val stream = Stream(listOf("event: changed", "data: {\"revision\":42}", "", ": heartbeat", ""))
        assertEquals(listOf(SpaceEvent.RevisionChanged(42)), events(stream).events().toList())
    }

}
