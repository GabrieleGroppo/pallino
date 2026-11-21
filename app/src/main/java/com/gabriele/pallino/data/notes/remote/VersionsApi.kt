package com.gabriele.pallino.data.notes.remote

import com.gabriele.pallino.data.account.CloudResult
import com.gabriele.pallino.data.notes.NoteVersion

/**
 * The version routes of Pallino Cloud's API v1 (`/v1/notes/{note}/versions`); a version or note the account doesn't
 * have answers null. [HttpVersionsApi] is the one that travels.
 */
internal interface VersionsApi {
    suspend fun list(server: String, token: String, note: String): CloudResult<List<NoteVersion>?>
    suspend fun read(server: String, token: String, note: String, version: String): CloudResult<NoteVersion?>
    suspend fun restore(server: String, token: String, note: String, version: String): CloudResult<Boolean>
}
