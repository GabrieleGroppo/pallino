/*
 * What a note page had written and not yet saved, kept in localStorage the moment the page goes out of sight (a tab
 * closed, the browser quit, another tab in front). The page saves a note 350 ms after the last key, through the
 * database's worker; a tab closed within that time took the last keys with it. Writing to localStorage is
 * synchronous, so the journal is there even when the save never reaches the database.
 *
 * Next time Pallino starts (or at once in another open tab), a draft is written into its note if the note is still as
 * the draft found it: the save never landed. If the note already has the draft, it landed. If it has changed in
 * another way since (another tab, the sync), what the draft changed is joined to what is there (mergeText.ts): neither
 * is lost. A draft without the text it started from (too long for the storage) is then older than what is there and is
 * let go: what is in the database is never overwritten with something older.
 *
 * No imports: the end-to-end tests read it too.
 */

export const DRAFTS_KEY = 'pallino-note-drafts';

/** A note's text as a page had it and never saved, and what the note was when the page started writing it. */
export interface NoteDraft {
	/** The note's title and text to write. */
	title: string;
	body: string;
	/** The note as it was saved before: its title, and its text's hash ([textHash]). */
	baseTitle: string;
	baseBody: string;
	/** Its text before, when there was room for it: what the draft changed can be told from it. */
	base?: string;
	/** The sole write still in flight when the page closed, if any. */
	pending?: { title: string; hash: string };
	/** When it was written down (epoch ms). */
	at: number;
}

/** What to do with a draft, given the note as it is now. */
export type DraftFate = 'write' | 'saved' | 'join' | 'older' | 'gone';

/** A short hash of [text] with its length (cyrb53): enough to tell whether a note's text is still the one it was. */
export function textHash(text: string): string {
	let h1 = 0xdeadbeef;
	let h2 = 0x41c6ce57;
	for (let i = 0; i < text.length; i++) {
		const c = text.charCodeAt(i);
		h1 = Math.imul(h1 ^ c, 2654435761);
		h2 = Math.imul(h2 ^ c, 1597334677);
	}
	h1 = Math.imul(h1 ^ (h1 >>> 16), 2246822507) ^ Math.imul(h2 ^ (h2 >>> 13), 3266489909);
	h2 = Math.imul(h2 ^ (h2 >>> 16), 2246822507) ^ Math.imul(h1 ^ (h1 >>> 13), 3266489909);
	return `${text.length}:${(h2 >>> 0).toString(36)}${(h1 >>> 0).toString(36)}`;
}

/** What becomes of [draft] with the note now [note] (null: there is none, deleted meanwhile). */
export function draftFate(draft: NoteDraft, note: { title: string; body: string } | null): DraftFate {
	if (!note) return 'gone';
	if (note.body === draft.body && note.title === draft.title) return 'saved';
	const hash = textHash(note.body);
	if (hash === draft.baseBody && note.title === draft.baseTitle) return 'write';
	if (hash === draft.pending?.hash && note.title === draft.pending.title) return 'write';
	return draft.base != null ? 'join' : 'older';
}

/** The drafts written down, by note id; none when the storage can't be read. */
export function readDrafts(storage: Storage | null): Record<string, NoteDraft> {
	try {
		const raw = storage?.getItem(DRAFTS_KEY);
		if (!raw) return {};
		const parsed = JSON.parse(raw) as unknown;
		if (parsed == null || typeof parsed !== 'object' || Array.isArray(parsed)) return {};
		const out: Record<string, NoteDraft> = {};
		for (const [id, v] of Object.entries(parsed as Record<string, unknown>)) {
			const d = v as Partial<NoteDraft> | null;
			if (d && typeof d.title === 'string' && typeof d.body === 'string' && typeof d.baseTitle === 'string' && typeof d.baseBody === 'string') {
				out[id] = { title: d.title, body: d.body, baseTitle: d.baseTitle, baseBody: d.baseBody, base: typeof d.base === 'string' ? d.base : undefined, pending: d.pending, at: typeof d.at === 'number' ? d.at : 0 };
			}
		}
		return out;
	} catch {
		return {};
	}
}

function writeDrafts(storage: Storage | null, drafts: Record<string, NoteDraft>): boolean {
	try {
		if (Object.keys(drafts).length === 0) storage?.removeItem(DRAFTS_KEY);
		else storage?.setItem(DRAFTS_KEY, JSON.stringify(drafts));
		return true;
	} catch {
		// full, or not allowed (a private window): the save on its way is all there is
		return false;
	}
}

/** Writes down [draft] for note [id], in place of an earlier one. */
export function keepDraft(storage: Storage | null, id: string, draft: NoteDraft): boolean {
	const others = readDrafts(storage);
	// the text it started from is given up before the one written
	return writeDrafts(storage, { ...others, [id]: draft }) || (draft.base != null && writeDrafts(storage, { ...others, [id]: { ...draft, base: undefined } }));
}

/** Lets go of note [id]'s draft; only if it is still [only] when given (a newer one written meanwhile stays). */
export function dropDraft(storage: Storage | null, id: string, only?: { title: string; body: string }) {
	const drafts = readDrafts(storage);
	const d = drafts[id];
	if (!d || (only && (d.body !== only.body || d.title !== only.title))) return;
	delete drafts[id];
	writeDrafts(storage, drafts);
}

/** The page's localStorage, or null where it can't be used. */
export function localDrafts(): Storage | null {
	try {
		return typeof localStorage === 'undefined' ? null : localStorage;
	} catch {
		return null;
	}
}
