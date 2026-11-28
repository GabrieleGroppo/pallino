package com.gabriele.pallino.data.settings

/**
 * How much of a space's colour the app shows, chosen in Profile:
 * - [Low]: grey headers, with the space's colour on its name, its dots and the main buttons;
 * - [High]: headers in the space's colour, as Pallino on the web, and an open note's top row; the notes, their cards and
 *   an open note's text, stay on the neutral grey;
 * - [Extra]: the notes too, their cards and an open note (its top row too), on a soft gradient of their space's tint.
 *
 * [key] is how it is saved. The versions before it kept a switch, `lowColour` ("false" for high colour), which is
 * still saved with it for them: [read] takes it when there is no [key], or one from a newer version.
 */
enum class ColourMode(val key: String) {
    Low("low"),
    High("high"),
    Extra("extra");

    companion object {
        val Default = Low

        fun read(key: String?, lowColour: String?): ColourMode =
            entries.firstOrNull { it.key == key } ?: if (lowColour == "false") High else Default
    }
}
