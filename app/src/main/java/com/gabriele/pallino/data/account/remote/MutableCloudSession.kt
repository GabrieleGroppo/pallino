package com.gabriele.pallino.data.account.remote

import com.gabriele.pallino.data.account.CloudProfile

/** The session as the account's repository changes it: started by signing in, forgotten by signing out. */
interface MutableCloudSession : CloudSession {
    /** Signed in on [server]: the session is kept until it ends. */
    fun start(server: String, signedIn: CloudApi.SignedIn)

    /** The profile as the server has it now: what the phone was last in step with. */
    fun profileSeen(profile: CloudProfile)

    /** No session any more; nothing else on the phone is touched. */
    fun forget()
}
