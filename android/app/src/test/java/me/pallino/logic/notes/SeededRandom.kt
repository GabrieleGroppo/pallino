package me.pallino.logic.notes

/** Numbers that look like chance, the same for the same [seed]: the ones the web's tests use, so both try the same things. */
internal class SeededRandom(private var seed: Long) {
    operator fun invoke(n: Int): Int {
        seed = seed * 48271 % 2147483647
        return (seed % n).toInt()
    }
}
