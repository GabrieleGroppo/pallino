package com.gabriele.pallino.data

import java.time.LocalDate

/** The date [n] days from today, for tests written in days from today. */
fun inDays(n: Int): LocalDate = LocalDate.now().plusDays(n.toLong())
