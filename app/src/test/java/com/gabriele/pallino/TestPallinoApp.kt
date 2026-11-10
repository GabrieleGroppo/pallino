package com.gabriele.pallino

/**
 * The app as Robolectric starts it for the tests (src/test/resources/robolectric.properties): the same, but its
 * database may be used on the test's thread, where the tests set data up through [com.gabriele.pallino.data.store].
 */
class TestPallinoApp : PallinoApp() {
    override val mainThreadQueries = true
}
