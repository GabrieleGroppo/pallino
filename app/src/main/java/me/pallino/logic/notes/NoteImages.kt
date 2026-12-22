package me.pallino.logic.notes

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

/**
 * "![words](img/…)" alone on a line: group 1 the words (escaped), 2 the path, 3 how wide it is shown, in percent of the
 * text, when it isn't all of it. The width is of this place, not of the file, in a comment other Markdown readers skip.
 */
internal val imageLineRe =
    Regex("""^ {0,3}!\[((?:\\.|[^\]\\\n])*)]\((img/[0-9a-f]{64}\.(?:webp|png|jpe?g|gif))\)(?: <!-- pallino: width=(\d{1,3})% -->)?[ \t]*$""")

/** "![words](img/…)" anywhere, for what reads a note's text without its pictures. */
private val imageRefRe = Regex("""!\[((?:\\.|[^\]\\\n])*)]\(img/[0-9a-f]{64}\.(?:webp|png|jpe?g|gif)\)(?: <!-- pallino: width=\d{1,3}% -->)?""")

/** Where the line of [text] with place [at] is, when it is a picture's and not in code or a formula; else null. */
fun pictureLineAt(text: String, at: Int): IntRange? {
    val start = text.lastIndexOf('\n', at - 1) + 1
    if (!text.startsWith("![", start) && !text.startsWith(" ", start)) return null
    val end = text.indexOf('\n', at).let { if (it < 0) text.length else it }
    return if (imageLineRe.matches(text.substring(start, end)) && !inPlainBlock(text, at)) start until end else null
}

/** The least a picture can be, in percent of the text's width. */
const val MIN_PICTURE_WIDTH = 20

/** [value] as a picture's width, in percent of the text's. */
fun pictureWidth(value: Int): Int = value.coerceIn(MIN_PICTURE_WIDTH, 100)

/** The picture's line [line] with the picture as wide as [width] percent of the text; another line stays as it is. */
fun resizePicture(line: String, width: Int): String {
    if (!imageLineRe.matches(line)) return line
    val size = pictureWidth(width)
    return line.substring(0, line.lastIndexOf(')') + 1) +
        (if (size == 100) "" else " <!-- pallino: width=$size% -->") + line.substring(line.trimEnd().length)
}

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
