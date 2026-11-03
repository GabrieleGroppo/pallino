package com.gabriele.pallino.data.account

import com.gabriele.pallino.data.account.local.SavedSession
import com.gabriele.pallino.data.account.local.SessionVault
import java.time.Clock
import java.time.Duration
import java.time.Instant
import java.time.ZoneId
import java.time.ZoneOffset

/** A session vault in memory. */
class MemoryVault(var saved: SavedSession? = null) : SessionVault {
    override fun load() = saved
    override fun save(session: SavedSession) { saved = session }
    override fun clear() { saved = null }
}

/** A clock the test moves. */
class MovingClock(var now: Instant) : Clock() {
    override fun instant(): Instant = now
    override fun getZone(): ZoneId = ZoneOffset.UTC
    override fun withZone(zone: ZoneId?): Clock = this
    fun advance(d: Duration) { now = now.plus(d) }
}
