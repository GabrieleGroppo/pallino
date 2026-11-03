package com.gabriele.pallino.logic.account

import com.gabriele.pallino.data.account.AccountRepository
import com.gabriele.pallino.data.account.CloudResult
import com.gabriele.pallino.data.spaces.SpaceSyncRepository

/**
 * Deletes the Pallino Cloud account (the cloud one, not this phone's): the server forgets it with everything it kept,
 * every phone is signed out, and this phone keeps all its data, now only here. What it knew of the account's spaces is
 * forgotten, so that another account gets them as new.
 */
class DeleteCloudAccount(private val account: AccountRepository, private val spaces: SpaceSyncRepository?) {
    suspend operator fun invoke(password: String): CloudResult<Unit> =
        account.deleteAccount(password).also { if (it is CloudResult.Ok) spaces?.forgetAccount() }
}
