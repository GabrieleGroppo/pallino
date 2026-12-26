package me.pallino.logic.notes

/** Numbers that look like chance, the same for the same [seed] on every platform (a Double holds every step exactly). */
internal class SeededRandom(private var seed: Double) {
    constructor(seed: Int) : this(seed.toDouble())

    operator fun invoke(n: Int): Int {
        seed = seed * 48271 % 2147483647
        return (seed % n).toInt()
    }
}
