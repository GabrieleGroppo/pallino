package com.gabriele.pallino.data.settings

/**
 * How much of a space's colour the app shows, chosen in Profile:
 * - [Low]: grey headers, with the space's colour on its name, its dots and the main buttons;
 * - [High]: headers in the space's colour, as Pallino on the web; an open note is on the grey, with an edge in its
 *   space's colour;
 * - [Extra]: an open note in its space's colour too, from edge to edge.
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
