import { strToU8, zipSync, type Zippable } from 'fflate';
import { IMAGE_DIR, imageFiles } from '$lib/logic/notes/noteImages';

/*
 * Notes as files with the pictures they show next to them, as the phone's zip has them: "img/<hash>.webp", the path
 * their text says ("![caption](img/<hash>.webp)"). Unzipped, the pictures are there for whatever reads Markdown from a
 * folder (Obsidian, a zip given to Notion), and Pallino reads the zip back.
 */

/** A file to save: a note alone, or a zip; [missing]: how many of its pictures couldn't be had. */
export interface SavedFile {
	name: string;
	data: string | Uint8Array<ArrayBuffer>;
	missing: number;
}

/** Reads the picture [file] ("<hash>.webp"), null when it can't be had. */
export type ReadPicture = (file: string) => Promise<Uint8Array | null>;

/** How many pictures are read at once. */
const READS = 6;

/** A zip of [texts] by their name, with the pictures [files] as [read] gives them. */
export async function zipNotes(texts: ReadonlyMap<string, string>, files: readonly string[], read: ReadPicture): Promise<{ bytes: Uint8Array<ArrayBuffer>; missing: number }> {
	const entries: Zippable = {};
	for (const [name, text] of texts) entries[name] = strToU8(text);
	const had = new Map<string, Uint8Array>();
	const waiting = [...files];
	// a few at a time: some can come from the account, and one that doesn't answer isn't waited for by all the others
	await Promise.all(
		Array.from({ length: Math.min(READS, waiting.length) }, async () => {
			for (let next = waiting.shift(); next; next = waiting.shift()) {
				const bytes = await read(next).catch(() => null);
				if (bytes) had.set(next, bytes);
			}
		})
	);
	let missing = 0;
	for (const file of files) {
		const bytes = had.get(file);
		// a picture is compressed already
		if (bytes) entries[`${IMAGE_DIR}/${file}`] = [bytes, { level: 0 }];
		else missing++;
	}
	return { bytes: zipSync(entries, { level: 6 }), missing };
}

/** Note [text] as the file [name], or as a zip of it and its pictures when it shows any. */
export async function bundleNote(name: string, text: string, read: ReadPicture): Promise<SavedFile> {
	const files = imageFiles(text);
	if (files.length === 0) return { name, data: text, missing: 0 };
	const { bytes, missing } = await zipNotes(new Map([[name, text]]), files, read);
	return { name: name.replace(/\.[^.]+$/, '.zip'), data: bytes, missing };
}
