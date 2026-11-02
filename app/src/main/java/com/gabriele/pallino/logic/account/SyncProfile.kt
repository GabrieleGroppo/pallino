package com.gabriele.pallino.logic.account

import com.gabriele.pallino.data.account.AccountRepository
import com.gabriele.pallino.data.account.CloudAccount
import com.gabriele.pallino.data.account.CloudError
import com.gabriele.pallino.data.account.CloudProfile
import com.gabriele.pallino.data.account.CloudResult
import com.gabriele.pallino.data.settings.SettingsRepository
import kotlinx.coroutines.flow.first

/**
 * Keeps the name in Profile and the one in the Pallino Cloud account the same. What the account says it was last
 * ([CloudAccount.SignedIn.profile]) tells which side changed: a name changed on the server (another phone) comes
 * here, one changed here goes there; when both changed, the server's wins. Only the profile is synced, for now.
 */
class SyncProfile(private val account: AccountRepository, private val settings: SettingsRepository) {
    /** Brings both sides in step; returns what went wrong, or null. Nothing to do when signed out. */
    suspend operator fun invoke(): CloudError? {
        val signedIn = account.observeAccount().first() as? CloudAccount.SignedIn ?: return null
        val synced = signedIn.profile
        val remote = when (val r = account.fetchProfile()) {
            is CloudResult.Ok -> r.value
            is CloudResult.Failed -> return r.error
        }
        val local = settings.observeSettings().first()
        val remoteChanged = !sameName(remote, synced.firstName, synced.lastName)
        val localChanged = !sameName(synced, local.firstName, local.lastName)
        return when {
            remoteChanged || !localChanged -> {
                takeFromServer(remote)
                null
            }
            // the server needs both parts of the name: a last name left empty here stays a local change
            local.firstName.isBlank() || local.lastName.isBlank() -> CloudError.Rejected("Pallino Cloud needs a first and a last name")
            else -> (account.updateProfile(local.firstName, local.lastName) as? CloudResult.Failed)?.error
        }
    }

    /** Right after signing in: the account's name is the one Profile shows from now on. */
    suspend fun takeFromServer(profile: CloudProfile) {
        val local = settings.observeSettings().first()
        if (!sameName(profile, local.firstName, local.lastName)) {
            settings.updateSettings { it.copy(firstName = profile.firstName, lastName = profile.lastName) }
        }
    }

    private fun sameName(p: CloudProfile, first: String, last: String) = p.firstName == first.trim() && p.lastName == last.trim()
}
