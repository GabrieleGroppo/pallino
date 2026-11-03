package com.gabriele.pallino.data.push

/** Registers only for a compatible configured server; false selects the periodic fallback. */
fun interface PushRegistrar { suspend fun register(): Boolean }
