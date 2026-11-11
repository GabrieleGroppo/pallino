package com.gabriele.pallino.data.local

/**
 * How far apart the order keys of two rows are when they are given anew ([orderKeys]): about twenty rows can go between
 * two neighbours, one at a time in the same place, before there is no room left.
 */
const val ORDER_STEP = 1L shl 20

/**
 * The order keys (`position`) of the rows of [ids], a list in its new order, from the keys they had ([old]; null for a
 * new row). The longest run of rows still in their order keeps its keys; each of the others gets one between its
 * neighbours', so adding or moving a row changes one key, and only that row is written again. When two neighbours have
 * no room left between them, the keys are all given anew, [ORDER_STEP] apart. Keys only order the rows: they aren't
 * indices, and they can be negative.
 */
fun orderKeys(ids: List<String>, old: (String) -> Long?): LongArray {
    val n = ids.size
    val before = arrayOfNulls<Long>(n).also { a -> ids.forEachIndexed { i, id -> a[i] = old(id) } }
    val kept = longestIncreasing(before)
    val keys = LongArray(n)
    var i = 0
    while (i < n) {
        if (kept[i]) {
            keys[i] = before[i]!!
            i++
            continue
        }
        // a run of rows to place, between the kept ones around it
        var j = i
        while (j < n && !kept[j]) j++
        val count = j - i
        val low = if (i > 0) keys[i - 1] else null
        val high = if (j < n) before[j]!! else null
        when {
            low == null && high == null -> for (k in 0 until count) keys[i + k] = k * ORDER_STEP
            low == null -> for (k in 0 until count) keys[i + k] = high!! - (count - k) * ORDER_STEP
            high == null -> for (k in 0 until count) keys[i + k] = low + (k + 1) * ORDER_STEP
            else -> {
                val step = (high - low) / (count + 1)
                if (step < 1) return LongArray(n) { it * ORDER_STEP }
                for (k in 0 until count) keys[i + k] = low + (k + 1) * step
            }
        }
        i = j
    }
    return keys
}

/** Which of [keys] make the longest strictly increasing run (nulls are never part of it), in O(n log n). */
private fun longestIncreasing(keys: Array<Long?>): BooleanArray {
    val n = keys.size
    // tails[l]: the index ending the best run of length l + 1 found so far; back: the index before each in its run
    val tails = IntArray(n)
    val back = IntArray(n) { -1 }
    var length = 0
    for (i in 0 until n) {
        val key = keys[i] ?: continue
        var lo = 0
        var hi = length
        while (lo < hi) {
            val mid = (lo + hi) ushr 1
            if (keys[tails[mid]]!! < key) lo = mid + 1 else hi = mid
        }
        if (lo > 0) back[i] = tails[lo - 1]
        tails[lo] = i
        if (lo == length) length++
    }
    val kept = BooleanArray(n)
    var at = if (length > 0) tails[length - 1] else -1
    while (at >= 0) {
        kept[at] = true
        at = back[at]
    }
    return kept
}
