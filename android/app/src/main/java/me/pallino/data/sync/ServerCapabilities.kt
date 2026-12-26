package me.pallino.data.sync

/**
 * What a Pallino Cloud server can do (GET /v1/capabilities). A server without `sync` there speaks [protocol] 1:
 * spaces and projects only, nothing shared. [kinds] are the contents it keeps in step; [sharing], [versions] and
 * [blobs] whether it has spaces shared between accounts, the versions of a note's text and the pictures of notes.
 * [pushProjectId] is the Firebase project its pushes come from, empty without them. [agent] is null on a server
 * without API keys. [projectIcons] allows an icon key on project writes, independently of the protocol number.
 */
data class ServerCapabilities(
    val protocol: Int = 1,
    val kinds: Set<String> = setOf("project"),
    val sharing: Boolean = false,
    val versions: Boolean = false,
    val blobs: Boolean = false,
    val limits: SyncLimits = SyncLimits(),
    val pushProjectId: String = "",
    val agent: AgentCapabilities? = null,
    val projectIcons: Boolean = false,
)

/**
 * The API keys of a server: how many one account may have ([keys]), how many records one listing of a key gives
 * ([page]), and for each kind of content ("project", "note", "task") the actions a key may be granted, in the order
 * to show them.
 */
data class AgentCapabilities(val keys: Int, val page: Int, val actions: Map<String, List<String>>)

/** What the server takes, announced so that the app keeps to it before sending; the defaults are protocol 1's. */
data class SyncLimits(
    val bodyBytes: Long = 1L shl 20,
    val writes: Int = 200,
    val noteTitleChars: Int = 500,
    val noteTextBytes: Long = 1L shl 20,
    val noteDataBytes: Int = 4096,
    val taskDataBytes: Int = 16384,
    val noteBlobs: Int = 100,
    val blobBytes: Long = 10L shl 20,
    val spaceMembers: Int = 50,
    val spaceInvitations: Int = 20,
    val noteVersions: Int = 50,
)
