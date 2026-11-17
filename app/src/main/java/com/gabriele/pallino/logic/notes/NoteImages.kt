package com.gabriele.pallino.logic.notes

/*
 * Pictures in a note (docs/PERFORMANCE.md, point 15): "![words](img/<hash>.webp)", a path relative to the note, the
 * file named by the SHA-256 of its bytes. The text stays Markdown any app reads (exported with its img/ folder), and
 * stays short: the picture is a file of its own. A picture alone on its line is a block, its words under it as the
 * caption (as pandoc does with implicit figures); inside a sentence it stays a link. A picture from the web
 * ("![](https://…)") stays a link to tap: opening a note asks the network for nothing.
 */

/** Where the pictures are, next to the notes: in the app's files, and in an exported zip. */
const val IMAGE_DIR = "img"

/** "img/<hash>.<ext>": a picture of the app's own. Group 1 is the file's name, 2 its hash. */
private val localImageRe = Regex("""\bimg/(([0-9a-f]{64})\.(?:webp|png|jpe?g|gif))""")

/** "![words](img/…)" alone on a line: group 1 the words (escaped), 2 the path. */
internal val imageLineRe = Regex("""^ {0,3}!\[((?:\\.|[^\]\\\n])*)]\((img/[0-9a-f]{64}\.(?:webp|png|jpe?g|gif))\)[ \t]*$""")

/** "![words](img/…)" anywhere, for what reads a note's text without its pictures. */
private val imageRefRe = Regex("""!\[((?:\\.|[^\]\\\n])*)]\(img/[0-9a-f]{64}\.(?:webp|png|jpe?g|gif)\)""")

/** The names of the pictures [text] shows ("<hash>.webp"), each once, in order. */
fun imageFiles(text: String): List<String> =
    if ("img/" !in text) emptyList() else localImageRe.findAll(text).map { it.groupValues[1] }.distinct().toList()

/** The hash of a picture's file name ("<hash>.webp" → "<hash>"). */
fun imageHash(file: String): String = file.substringBefore('.')

/** The line that shows the picture [file] (its name in img/), with [caption] under it. */
fun imageLine(file: String, caption: String = ""): String =
    "![" + caption.replace("\\", "\\\\").replace("[", "\\[").replace("]", "\\]") + "]($IMAGE_DIR/$file)"

/**
 * [text] with each picture as its words, or nothing: what the AI and the similar notes read. A picture says nothing
 * to them, and a hash would look like words.
 */
fun withoutImages(text: String): String =
    if ("img/" !in text) text else text.replace(imageRefRe) { unescapeCaption(it.groupValues[1]) }

/** A caption as it reads: "\[" is "[". */
internal fun unescapeCaption(words: String): String = words.replace(Regex("""\\([\\\[\]])"""), "$1")
