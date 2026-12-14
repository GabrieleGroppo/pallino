package com.gabriele.pallino.data.settings

/**
 * How much of a space's colour the app shows, as its theme says ([AppTheme.colour]):
 * - [Low]: grey headers, with the space's colour on its name, its dots and the main buttons;
 * - [Extra]: the theme Fireworks: headers in the space's colour, and the notes too, their cards and an open note (its
 *   top row too), on a soft gradient of their space's tint.
 *
 * [key] is how it is saved, for the versions before themes took it: there it was a choice of its own, with a high
 * colour between the two (now low), and before it a switch, `lowColour`.
 */
enum class ColourMode(val key: String) {
    Low("low"),
    Extra("extra");

    companion object {
        val Default = Low

        /** As saved by a version that let it be chosen: extra high, or else low ("high" and the switch alike). */
        fun read(key: String?): ColourMode = entries.firstOrNull { it.key == key } ?: Default
    }
}
