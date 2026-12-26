package me.pallino.ui.notes

import me.pallino.data.ai.PhotoReading

/** What the user is told when the text of a photo didn't come; null for a text read. */
fun photoReadingMessage(reading: PhotoReading): String? = when (reading) {
    is PhotoReading.Read -> null
    PhotoReading.NoText -> "No text found in that photo"
    PhotoReading.Unreadable -> "Couldn’t open that picture"
    PhotoReading.NotReady -> "Google Play services is still installing the text reader. Try again in a minute."
    PhotoReading.Unavailable -> "This phone can’t read photos. Profile → AI can read them in the cloud with your key."
    PhotoReading.KeyMissing -> "Photos are read in the cloud: add your key in Profile → AI."
    PhotoReading.KeyRejected -> "The AI service didn't accept your key. Change it in Profile → AI."
    PhotoReading.NoCredit -> "Your AI account has no plan or credit. Add one on the service's site."
    PhotoReading.RateLimited -> "Your AI key is over its quota for now. Try again later."
    PhotoReading.Offline -> "Couldn't reach the AI service. Check the connection and try again."
    PhotoReading.Failed -> "Couldn’t read the text of that photo"
}
