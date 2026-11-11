/*
 * A bookmark's body, ordinary Markdown (logic/bookmarks/BookmarkMarkdown.kt): a paragraph the app writes with what
 * the site says, then the user's notes after a blank line.
 *
 *     [The page's title](<https://example.org/page> "bookmark")
 *     ![Preview](<https://example.org/photo.jpg>)
 *     > The page's description
 *
 *     The notes…
 */

export interface BookmarkPreview {
	url: string;
	title: string;
	description: string;
	imageUrl: string | null;
}

const LINK = /^\[((?:\\.|[^\]\\])*)\]\(<([^>]+)> "bookmark"\)$/u;
const IMAGE = /^!\[Preview\]\(<([^>]+)>\)$/u;
const DESCRIPTION = /^> (.*)$/u;

/** An absolute HTTP(S) URL, adding https:// when an address with a dot in its name was written; else null. */
export function bookmarkUrl(text: string): string | null {
	const trimmed = text.trim();
	if (trimmed === '' || /[\s<>"]/u.test(trimmed)) return null;
	const scheme = trimmed.includes('://');
	try {
		const u = new URL(scheme ? trimmed : `https://${trimmed}`);
		if (u.protocol !== 'http:' && u.protocol !== 'https:') return null;
		if (!u.hostname || u.username || u.password) return null;
		if (!scheme && !u.hostname.replace(/^\.+|\.+$/g, '').includes('.')) return null;
		return u.href;
	} catch {
		return null;
	}
}

function escape(text: string): string {
	return text
		.replace(/\s+/gu, ' ')
		.trim()
		.replace(/[\\[\]*_`<>#!&=~|]/g, (m) => `\\${m}`);
}

function unescape(text: string): string {
	return text.replace(/\\([!-/:-@[-`{-~])/g, '$1');
}

export function writeBookmark(preview: BookmarkPreview, notes = ''): string {
	let out = `[${escape(preview.title.trim() || preview.url)}](<${preview.url}> "bookmark")`;
	if (preview.imageUrl && bookmarkUrl(preview.imageUrl)) out += `\n![Preview](<${preview.imageUrl}>)`;
	if (preview.description.trim()) out += `\n> ${escape(preview.description)}`;
	if (notes.trim()) out += '\n\n' + notes.trimEnd().replace(/^[\r\n]+/, '');
	return out;
}

function header(body: string): { preview: BookmarkPreview; end: number } | null {
	const lines = body.split('\n');
	let i = lines.findIndex((l) => l.trim() !== '');
	if (i < 0) return null;
	const m = LINK.exec(lines[i].trim());
	if (!m) return null;
	const target = bookmarkUrl(m[2]);
	if (!target) return null;
	i++;
	const pic = lines[i] != null ? IMAGE.exec(lines[i].trim()) : null;
	const picture = pic ? bookmarkUrl(pic[1]) : null;
	if (picture) i++;
	const d = lines[i] != null ? DESCRIPTION.exec(lines[i].trimEnd()) : null;
	if (d) i++;
	return { preview: { url: target, title: unescape(m[1]), description: unescape(d?.[1] ?? ''), imageUrl: picture }, end: i };
}

/** What the site said, or null when [body] doesn't start with a bookmark's link. */
export function readBookmark(body: string): BookmarkPreview | null {
	return header(body)?.preview ?? null;
}

/** Where the notes start in [body], so that their lines keep their numbers. */
export function bookmarkNotesOffset(body: string): number {
	const head = header(body);
	if (!head) return 0;
	const lines = body.split('\n');
	const first = lines[head.end]?.trim() === '' ? head.end + 1 : head.end;
	return first >= lines.length ? body.length : lines.slice(0, first).reduce((n, l) => n + l.length + 1, 0);
}

/** The user's Markdown after the site's paragraph; all of [body] when it isn't a bookmark's. */
export function bookmarkNotes(body: string): string {
	return body.slice(bookmarkNotesOffset(body));
}

/** The line of [body] the notes start on (0 when it isn't a bookmark's). */
export function bookmarkNotesLine(body: string): number {
	return body.slice(0, bookmarkNotesOffset(body)).split('\n').length - 1;
}
