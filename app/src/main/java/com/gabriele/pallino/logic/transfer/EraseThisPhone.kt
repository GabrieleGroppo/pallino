package com.gabriele.pallino.logic.transfer

import com.gabriele.pallino.data.account.AccountRepository
import com.gabriele.pallino.data.transfer.TransferRepository

/**
 * Erase all data: this phone's account, not the cloud one. Everything on the phone goes and the welcome screen comes
 * back; the phone signs out of Pallino Cloud too, so that the account's spaces don't come back by themselves. The
 * account and what the server keeps stay: signing in again brings them back.
 */
class EraseThisPhone(private val account: AccountRepository, private val transfer: TransferRepository) {
    suspend operator fun invoke() {
        // first: signed out, the changes the erase makes start no sync
        account.signOut()
        transfer.eraseAll()
    }
}
