package com.gabriele.pallino.data.account.remote

import java.time.Instant

/**
 * A session's pair of tokens: [access] is sent with every call until [accessExpiresAt] (15 minutes), [refresh] renews
 * both until [refreshExpiresAt] (90 days from the last renewal). Each renewal spends the refresh token it uses.
 */
data class SessionTokens(val access: String, val accessExpiresAt: Instant, val refresh: String, val refreshExpiresAt: Instant)
