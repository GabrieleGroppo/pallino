import type { AppContainer } from '$lib/app/AppContainer';
import { first } from '$lib/data/Flow';
import type { NoteId } from '$lib/data/ids';
import { mergeText } from '$lib/logic/notes/mergeText';
import { DRAFTS_KEY, draftFate, dropDraft, localDrafts, readDrafts } from './draftJournal';

/**
 * Writes into their notes the drafts a page wrote down and never saved (draftJournal.ts), joined with what the note has
 * become since, and lets every one of them go. At start, and in an open tab when another writes one down (it may
 * be closing, and its save may never land): a moment later, so that a save on its way lands first.
 */
export function recoverNoteDrafts(app: AppContainer): () => void {
	let running: Promise<void> | null = null;
	let again = false;
	const recover = async () => {
		const storage = localDrafts();
		for (const [id, draft] of Object.entries(readDrafts(storage))) {
			try {
				const note = await first(app.notes.observeNote(id as NoteId));
				const fate = draftFate(draft, note);
				if (note && (fate === 'write' || fate === 'join')) {
					const body = fate === 'write' ? draft.body : mergeText(draft.base!, draft.body, note.body);
					const title = fate === 'write' || (draft.title !== draft.baseTitle && note.title === draft.baseTitle) ? draft.title : note.title;
					if (body !== note.body || title !== note.title) {
						await app.notes.update({ ...note, title, body }, note);
						await app.notes.commit(note.id);
					}
				}
				dropDraft(storage, id, draft);
			} catch (e) {
				// kept for the next start
				console.error('Pallino: a draft could not be saved', e);
			}
		}
	};
	const run = () => {
		if (running) {
			again = true;
			return;
		}
		running = app.ready
			.then(recover)
			.catch(() => {})
			.finally(() => {
				running = null;
				if (again) {
					again = false;
					run();
				}
			});
	};
	run();
	let timer: ReturnType<typeof setTimeout> | null = null;
	const onStorage = (e: StorageEvent) => {
		if (e.key !== DRAFTS_KEY || !e.newValue) return;
		if (timer) clearTimeout(timer);
		timer = setTimeout(run, 2000);
	};
	window.addEventListener('storage', onStorage);
	return () => {
		window.removeEventListener('storage', onStorage);
		if (timer) clearTimeout(timer);
	};
}
