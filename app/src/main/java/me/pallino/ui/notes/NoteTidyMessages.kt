package me.pallino.ui.notes

import me.pallino.data.ai.NoteTidy

/** What the user is told when a note couldn't be tidied, as on the web; null for one tidied. */
fun noteTidyMessage(tidy: NoteTidy): String? = when (tidy) {
    is NoteTidy.Success -> null
    NoteTidy.KeyMissing, NoteTidy.Unavailable -> "Tidy runs in the cloud: add your key in Profile → AI."
    NoteTidy.KeyRejected -> "The AI service didn't accept your key. Change it in Profile → AI."
    NoteTidy.NoCredit -> "Your AI account has no plan or credit. Add one on the service's site."
    NoteTidy.RateLimited -> "Your AI key is over its quota for now. Try again later."
    NoteTidy.Offline -> "Couldn't reach the AI service. Check the connection and try again."
    is NoteTidy.InputTooLong -> "Too long to tidy: AI takes notes of up to ${tidy.maxUtf8Bytes / 1000} KB."
    NoteTidy.InvalidResponse -> "The AI changed more than the layout, or didn’t finish. The note stays as it was."
    NoteTidy.Failed -> "Couldn't tidy the note. It stays as it was."
}
