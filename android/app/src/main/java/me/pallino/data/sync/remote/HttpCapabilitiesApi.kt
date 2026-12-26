package me.pallino.data.sync.remote

import me.pallino.data.account.CloudResult
import me.pallino.data.remote.CloudHttp
import me.pallino.data.remote.CloudJson
import me.pallino.data.sync.AgentCapabilities
import me.pallino.data.sync.ServerCapabilities
import me.pallino.data.sync.SyncLimits
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/** [CapabilitiesApi] over HTTP, as JSON. A server that says nothing of `sync` is read as protocol 1. */
internal class HttpCapabilitiesApi(private val http: CloudHttp) : CapabilitiesApi {
    override suspend fun capabilities(server: String): CloudResult<ServerCapabilities> =
        http.call(server, "GET", "/v1/capabilities") { CloudJson.decodeFromString<CapabilitiesDto>(it).toModel() }
}

@Serializable
internal data class CapabilitiesDto(
    @SerialName("push_project_id") val pushProjectId: String = "",
    val sync: SyncCapabilitiesDto? = null,
    val agent: AgentCapabilitiesDto? = null,
) {
    fun toModel(): ServerCapabilities {
        val agent = agent?.toModel()
        val s = sync ?: return ServerCapabilities(pushProjectId = pushProjectId, agent = agent)
        return ServerCapabilities(s.protocol, s.kinds.toSet(), s.sharing, s.versions, s.blobs, s.limits.toModel(), pushProjectId, agent,
            projectIcons = s.projectIcons)
    }
}

/** `agent`: the API keys, on a server that has them. */
@Serializable
internal data class AgentCapabilitiesDto(val keys: Int = 0, val page: Int = 0, val actions: Map<String, List<String>> = emptyMap()) {
    fun toModel() = AgentCapabilities(keys, page, actions)
}

@Serializable
internal data class SyncCapabilitiesDto(val protocol: Int = 1, val kinds: List<String> = listOf("project"), val sharing: Boolean = false,
    val versions: Boolean = false, val blobs: Boolean = false, val limits: LimitsDto = LimitsDto(),
    @SerialName("project_icons") val projectIcons: Boolean = false)

@Serializable
internal data class LimitsDto(
    @SerialName("body_bytes") val bodyBytes: Long = SyncLimits().bodyBytes,
    val writes: Int = SyncLimits().writes,
    @SerialName("note_title_chars") val noteTitleChars: Int = SyncLimits().noteTitleChars,
    @SerialName("note_text_bytes") val noteTextBytes: Long = SyncLimits().noteTextBytes,
    @SerialName("note_data_bytes") val noteDataBytes: Int = SyncLimits().noteDataBytes,
    @SerialName("task_data_bytes") val taskDataBytes: Int = SyncLimits().taskDataBytes,
    @SerialName("note_blobs") val noteBlobs: Int = SyncLimits().noteBlobs,
    @SerialName("blob_bytes") val blobBytes: Long = SyncLimits().blobBytes,
    @SerialName("space_members") val spaceMembers: Int = SyncLimits().spaceMembers,
    @SerialName("space_invitations") val spaceInvitations: Int = SyncLimits().spaceInvitations,
    @SerialName("note_versions") val noteVersions: Int = SyncLimits().noteVersions,
) {
    fun toModel() = SyncLimits(bodyBytes, writes, noteTitleChars, noteTextBytes, noteDataBytes, taskDataBytes, noteBlobs, blobBytes,
        spaceMembers, spaceInvitations, noteVersions)
}
