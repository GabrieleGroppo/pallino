/*
 * Pictures in a note, as on the phone (logic/notes/NoteImages.kt): "![words](img/<hash>.webp)", a path relative to the
 * note, the file named by the SHA-256 of its bytes. A picture alone on its line is a block, its words under it as the
 * caption; inside a sentence it stays a link. A picture from the web ("![](https://…)") stays a link: opening a note
 * asks the network for nothing but the account's own pictures.
 */

/** Where the pictures are, next to the notes: in an exported zip, and in the text's paths. */
export const IMAGE_DIR = 'img';

const IMAGE_RE = /\bimg\/(([0-9a-f]{64})\.(?:webp|png|jpe?g|gif))/g;

// Width belongs to this occurrence, not to the file. Other Markdown readers can ignore the comment.
export const MIN_PICTURE_WIDTH = 20;
/** How far in a picture can be: under an item at the deepest level a list has (markdownBlocks.ts, MAX_LEVEL). */
export const MAX_PICTURE_LEVEL = 4;
/**
 * Group 1 the words (escaped), 2 the path, 3 the optional width in percent. Any indent: under an item of a list it says
 * which one the picture is of (pictureIndent.ts).
 */
export const imageLineRe = /^[ \t]*!\[((?:\\.|[^\]\\\n])*)\]\((img\/[0-9a-f]{64}\.(?:webp|png|jpe?g|gif))\)(?: <!-- pallino: width=(\d{1,3})% -->)?[ \t]*$/;

export function pictureWidth(value: number): number {
	return Number.isFinite(value) ? Math.max(MIN_PICTURE_WIDTH, Math.min(100, Math.round(value))) : 100;
}

/** Leave indentation, caption escapes and trailing spaces exactly as written. */
export function resizePicture(line: string, width: number): string {
	const match = imageLineRe.exec(line);
	if (!match) return line;
	const size = pictureWidth(width);
	const end = line.lastIndexOf(')') + 1;
	const trailing = line.slice(line.trimEnd().length);
	return line.slice(0, end) + (size === 100 ? '' : ' <!-- pallino: width=' + size + '% -->') + trailing;
}

/** [line] (a picture's) with [caption] under it: its indent, path and width as they were. One line, as Markdown has it. */
export function captionPicture(line: string, caption: string): string {
	const match = imageLineRe.exec(line);
	if (!match) return line;
	const from = line.indexOf('![') + 2;
	return line.slice(0, from) + escapeCaption(caption) + line.slice(from + match[1].length);
}

/** "![words](img/…)" anywhere, for what reads a note's text without its pictures. */
const imageRefRe = /!\[((?:\\.|[^\]\\\n])*)\]\(img\/[0-9a-f]{64}\.(?:webp|png|jpe?g|gif)\)(?: <!-- pallino: width=\d{1,3}% -->)?/g;

/** The pictures a text shows, by file name ("<sha256>.webp"), each once, in order. */
export function imageFiles(text: string): string[] {
	if (!text.includes('img/')) return [];
	return [...new Set([...text.matchAll(IMAGE_RE)].map((m) => m[1]))];
}

/** The hash of a picture's file name ("<hash>.webp" → "<hash>"). */
export function imageHash(file: string): string {
	return file.split('.')[0];
}

/** The file's name of a picture's path in the text ("img/<hash>.webp" → "<hash>.webp"). */
export function pictureName(path: string): string {
	return path.startsWith(`${IMAGE_DIR}/`) ? path.slice(IMAGE_DIR.length + 1) : path;
}

/** A caption as it reads: "\[" is "[". */
export function unescapeCaption(words: string): string {
	return words.replace(/\\([\\[\]])/g, '$1');
}

/** A caption as it is written in the text: on one line, its brackets escaped. */
export function escapeCaption(caption: string): string {
	return caption.replace(/\s*\n\s*/g, ' ').replace(/[\\[\]]/g, '\\$&');
}

/** [text] with each picture as its words, or nothing: what reads a note without its pictures (a hash isn't words). */
export function withoutImages(text: string): string {
	return text.includes('img/') ? text.replace(imageRefRe, (_m, words: string) => unescapeCaption(words)) : text;
}

/** The type of a picture's file, by its name. */
export function pictureType(file: string): string {
	const ext = file.slice(file.lastIndexOf('.') + 1).toLowerCase();
	return ext === 'png' ? 'image/png' : ext === 'gif' ? 'image/gif' : ext === 'jpg' || ext === 'jpeg' ? 'image/jpeg' : 'image/webp';
}

/** The line that shows the picture [file] (its name in img/), with [caption] under it. */
export function imageLine(file: string, caption = ''): string {
	return `![${escapeCaption(caption)}](${IMAGE_DIR}/${file})`;
}

/** The hashes of the pictures a text shows, each once. */
export function imageHashes(text: string): string[] {
	return [...new Set(imageFiles(text).map(imageHash))];
}

/** The extension a picture of type [mime] has here (one of those pallino-cloud takes). */
export function pictureExtension(mime: string): string {
	return mime === 'image/png' ? 'png' : mime === 'image/jpeg' ? 'jpg' : mime === 'image/gif' ? 'gif' : 'webp';
}
