import type { AppContainer } from '$lib/app/AppContainer';
import type { SpaceId } from '$lib/data/ids';

/** The files notes are imported from: a note, a zip of notes, or notes with their pictures. */
export const NOTE_FILES = '.md,.markdown,.txt,.pallino,.zip';

/** The notes of the [files] chosen go into [space]; returns how many, in words. */
export async function importNoteFiles(app: AppContainer, files: File[], space: SpaceId): Promise<string> {
	const read = await Promise.all(files.map(async (f) => ({ name: f.name, bytes: new Uint8Array(await f.arrayBuffer()) })));
	const n = await app.transfer.importNotes(read, space);
	return `${n} ${n === 1 ? 'note' : 'notes'}`;
}
