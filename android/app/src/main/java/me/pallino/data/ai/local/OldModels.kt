package me.pallino.data.ai.local

import java.io.File

/**
 * The language models downloaded for the AI that ran on the phone until 0.31: files of up to 2.6 GB that nothing reads
 * any more, nor could the user remove from Profile.
 */
internal object OldModels {
    /** Deletes them from [folder] (the app's files left out of the backups); with none, it only looks. */
    fun forget(folder: File) {
        File(folder, "ai-models").deleteRecursively()
    }
}
