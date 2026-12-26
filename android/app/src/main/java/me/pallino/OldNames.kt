@file:Suppress("PackageDirectoryMismatch")

package com.gabriele.pallino

/**
 * The New task widget under its name from before the package was me.pallino. The widgets already on a home screen are
 * bound to it: under the new name only, Android would take them off at the update. The manifest registers this one.
 */
class NewTaskWidget : me.pallino.NewTaskWidget()
