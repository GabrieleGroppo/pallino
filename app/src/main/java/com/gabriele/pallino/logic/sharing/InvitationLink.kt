package com.gabriele.pallino.logic.sharing

/**
 * The forms of an invitation's link. The server gives `https://<server>/invite#<secret>`, to send in a message; its QR
 * code carries [forApp] instead, `pallino://invite#<secret>`, which a camera hands straight to the app instead of a
 * browser. Only the secret matters: whoever joins does it on the server of their own account ([onServer]).
 */
object InvitationLink {
    const val SCHEME = "pallino"
    const val HOST = "invite"

    /** The link [link] as the app opens it, or null if it has no secret. */
    fun forApp(link: String): String? = secretOf(link)?.let { "$SCHEME://$HOST#$it" }

    /** Whether [link] is one [forApp] made. */
    fun isForApp(link: String): Boolean = link.trim().startsWith("$SCHEME://$HOST#") && secretOf(link) != null

    /** The invitation [link] on [server] (`https://<server>/invite#<secret>`), or [link] itself if it has no secret. */
    fun onServer(link: String, server: String): String =
        secretOf(link)?.let { "${server.trim().trimEnd('/')}/invite#$it" } ?: link

    /** What follows `#` in an invitation's link: 43 base64url characters. */
    fun secretOf(link: String): String? = link.trim().substringAfterLast('#').takeIf { SECRET.matches(it) }

    private val SECRET = Regex("^[A-Za-z0-9_-]{43}$")
}
