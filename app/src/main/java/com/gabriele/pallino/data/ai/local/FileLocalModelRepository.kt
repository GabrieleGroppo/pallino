package com.gabriele.pallino.data.ai.local

import com.gabriele.pallino.data.ai.LocalModel
import com.gabriele.pallino.data.ai.LocalModelRepository
import com.gabriele.pallino.data.ai.ModelState
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/** [directory] is under Android's noBackupFilesDir. Model operations and inference share one lease. */
class FileLocalModelRepository internal constructor(
    private val directory: File,
    internal val lease: Mutex = Mutex(),
    private val io: CoroutineDispatcher = Dispatchers.IO,
    private val artifactFor: (LocalModel) -> ModelArtifact = { it.artifact() },
    private val connect: (String) -> HttpURLConnection = { URL(it).openConnection() as HttpURLConnection },
) : LocalModelRepository {
    private val mutable = MutableStateFlow(LocalModel.entries.associateWith { ModelState(artifactFor(it).bytes) })
    override val states = mutable.asStateFlow()
    internal fun file(model: LocalModel) = File(directory, artifactFor(model).filename)

    override suspend fun refresh() = withContext(io) {
        lease.withLock {
            directory.mkdirs()
            LocalModel.entries.forEach { model ->
                File(directory, artifactFor(model).filename + ".part").delete()
                mutable.update { it + (model to ModelState(artifactFor(model).bytes, file(model).length())) }
            }
        }
    }

    override suspend fun download(model: LocalModel) = withContext(io) {
        lease.withLock {
            val artifact = artifactFor(model)
            directory.mkdirs()
            val target = file(model)
            val temporary = File(directory, artifact.filename + ".part")
            fun publish(bytes: Long? = null, error: String? = null) {
                mutable.update { it + (model to ModelState(artifact.bytes, target.length(), bytes, error)) }
            }
            publish(0)
            var connection: HttpURLConnection? = null
            try {
                check(directory.usableSpace > artifact.bytes + 64L * 1024 * 1024) { "Not enough free storage" }
                connection = connect(artifact.url)
                connection.connectTimeout = 20_000
                connection.readTimeout = 5_000
                check(connection.responseCode == 200) { "Download unavailable (HTTP ${connection.responseCode})" }
                val digest = MessageDigest.getInstance("SHA-256")
                var count = 0L
                var published = 0L
                connection.inputStream.use { input ->
                    temporary.outputStream().use { output ->
                        val buffer = ByteArray(64 * 1024)
                        while (true) {
                            currentCoroutineContext().ensureActive()
                            val read = input.read(buffer)
                            if (read < 0) break
                            count += read
                            check(count <= artifact.bytes) { "Unexpected model size" }
                            output.write(buffer, 0, read)
                            digest.update(buffer, 0, read)
                            if (count - published >= 1024 * 1024) { publish(count); published = count }
                        }
                        output.fd.sync()
                    }
                }
                currentCoroutineContext().ensureActive()
                check(count == artifact.bytes && digest.digest().joinToString("") { "%02x".format(it) } == artifact.sha256) { "Model integrity check failed" }
                check(temporary.renameTo(target)) { "Cannot activate model" }
                publish()
            } catch (cancelled: CancellationException) {
                publish()
                throw cancelled
            } catch (error: Exception) {
                currentCoroutineContext().ensureActive()
                publish(error = error.message ?: "Download failed. Try again.")
            } finally {
                connection?.disconnect()
                temporary.delete()
                mutable.update { states -> states + (model to states.getValue(model).copy(installedBytes = target.length(), downloadedBytes = null)) }
            }
        }
    }

    override suspend fun remove(model: LocalModel) = withContext(io) {
        lease.withLock {
            val removed = !file(model).exists() || file(model).delete()
            mutable.update { it + (model to ModelState(artifactFor(model).bytes, file(model).length(), error = if (removed) null else "Cannot remove model. Try again.")) }
        }
    }
}
