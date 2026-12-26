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

/** How narrow a picture can be made, in percent of the page. */
const val MIN_PICTURE_WIDTH = 20

/**
 * "![words](img/…)" alone on a line: group 1 the words (escaped), 2 the path, 3 how wide it is shown, in percent, when
 * it was made narrower. The width is a comment, as the web writes it: it is this place's, not the file's, and other
 * apps don't see it.
 */
internal val imageLineRe = Regex("""^ {0,3}!\[((?:\\.|[^\]\\\n])*)]\((img/[0-9a-f]{64}\.(?:webp|png|jpe?g|gif))\)(?: <!-- pallino: width=(\d{1,3})% -->)?[ \t]*$""")

/** "![words](img/…)" anywhere, for what reads a note's text without its pictures. */
private val imageRefRe = Regex("""!\[((?:\\.|[^\]\\\n])*)]\(img/[0-9a-f]{64}\.(?:webp|png|jpe?g|gif)\)(?: <!-- pallino: width=\d{1,3}% -->)?""")

/** The names of the pictures [text] shows ("<hash>.webp"), each once, in order. */
fun imageFiles(text: String): List<String> =
    if ("img/" !in text) emptyList() else localImageRe.findAll(text).map { it.groupValues[1] }.distinct().toList()

/** The hash of a picture's file name ("<hash>.webp" → "<hash>"). */
fun imageHash(file: String): String = file.substringBefore('.')

/** The line that shows the picture [file] (its name in img/), with [caption] under it. */
fun imageLine(file: String, caption: String = ""): String =
    "![" + escapeCaption(caption) + "]($IMAGE_DIR/$file)"

/** [width], in percent of the page, as a picture can have it. */
fun pictureWidth(width: Int): Int = width.coerceIn(MIN_PICTURE_WIDTH, 100)

/** A picture's [line] shown [width] percent wide; its indent, words and trailing spaces stay. Any other line as it is. */
fun resizePicture(line: String, width: Int): String {
    if (!imageLineRe.matches(line)) return line
    val size = pictureWidth(width)
    val end = line.lastIndexOf(')') + 1
    val trailing = line.substring(line.trimEnd().length)
    return line.substring(0, end) + (if (size == 100) "" else " <!-- pallino: width=$size% -->") + trailing
}

/** A picture alone on its line, from [start] to [end] (not included) of the text. */
data class PictureLine(val start: Int, val end: Int, val path: String, val caption: String, val width: Int)

/** The picture whose line has place [at] of [text], or null. */
fun pictureLineAt(text: String, at: Int): PictureLine? {
    if (at !in 0..text.length) return null
    val start = text.lastIndexOf('\n', at - 1) + 1
    val end = text.indexOf('\n', at).let { if (it < 0) text.length else it }
    val m = imageLineRe.matchEntire(text.substring(start, end)) ?: return null
    return PictureLine(start, end, m.groupValues[2], unescapeCaption(m.groupValues[1]), widthIn(m))
}

/** [text] with [words] under the picture at [at], on one line. */
fun withCaption(text: String, at: Int, words: String): String {
    val p = pictureLineAt(text, at) ?: return text
    val written = imageLineRe.matchEntire(text.substring(p.start, p.end))!!.groups[1]!!.range
    return text.replaceRange(p.start + written.first, p.start + written.last + 1, escapeCaption(words.replace('\n', ' ').trim()))
}

/** [text] with the picture at [at] [width] percent wide. */
fun withPictureWidth(text: String, at: Int, width: Int): String {
    val p = pictureLineAt(text, at) ?: return text
    return text.replaceRange(p.start, p.end, resizePicture(text.substring(p.start, p.end), width))
}

/** [text] without the picture at [at], nor its line. */
fun withoutPicture(text: String, at: Int): String {
    val p = pictureLineAt(text, at) ?: return text
    return when {
        p.end < text.length -> text.removeRange(p.start, p.end + 1)
        p.start > 0 -> text.removeRange(p.start - 1, p.end)
        else -> ""
    }
}

/** The width a match of [imageLineRe] says; the whole page when it says none. */
internal fun widthIn(m: MatchResult): Int = m.groupValues[3].toIntOrNull()?.let(::pictureWidth) ?: 100

/**
 * [text] with each picture as its words, or nothing: what the AI and the similar notes read. A picture says nothing
 * to them, and a hash would look like words.
 */
fun withoutImages(text: String): String =
    if ("img/" !in text) text else text.replace(imageRefRe) { unescapeCaption(it.groupValues[1]) }

/** [words] as a picture's caption is written: "[" is "\[". */
internal fun escapeCaption(words: String): String = words.replace("\\", "\\\\").replace("[", "\\[").replace("]", "\\]")

/** A caption as it reads: "\[" is "[". */
internal fun unescapeCaption(words: String): String = words.replace(Regex("""\\([\\\[\]])"""), "$1")
