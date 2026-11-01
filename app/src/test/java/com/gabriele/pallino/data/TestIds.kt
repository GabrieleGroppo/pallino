package com.gabriele.pallino.data

import android.content.Context
import com.gabriele.pallino.data.local.PallinoDatabase
import com.gabriele.pallino.data.local.RoomPersistence

/** The id of the space at position [n] among the store's spaces (a made-up one when there is none there). */
fun sid(n: Int): SpaceId = Spaces.getOrNull(n)?.id ?: SpaceId("space-$n")

/** A task id for tests written with numbers. */
fun tid(n: Int) = TaskId("$n")

/** The store's database on a file, as on the phone: a new instance on the same file is the app started again. */
fun testPersistence(context: Context) = RoomPersistence(PallinoDatabase.open(context))
