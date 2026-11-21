package com.gabriele.pallino.data.sync

/**
 * A project the Pallino Cloud account refused as it is: it isn't sent again until it changes. [reason] is the field
 * the account named (`name`: empty, longer than 100 characters or on more than one line).
 */
data class RefusedProject(val name: String, val reason: String)
