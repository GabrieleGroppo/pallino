import type { AppContainer } from '$lib/app/AppContainer';
import { first } from '$lib/data/Flow';
import type { NoteId, ProjectId, SpaceId } from '$lib/data/ids';
import type { Note } from '$lib/data/notes/Note';
import { capTags, type Task } from '$lib/data/tasks/Task';
import { noteExport, noteFileName } from '$lib/data/transfer/NoteFiles';
import type { SavedFile } from '$lib/data/transfer/NoteBundle';
import { parseTask } from '$lib/logic/core/sharedCore';
import { mergeText } from '$lib/logic/notes/mergeText';
import { hasAutoTitle, plainText, titleFollowingText } from '$lib/logic/notes/NoteLanguage';
import { inNoProject, inProject } from '$lib/logic/notes/noteProjects';
import { taskLinesIn, TASK_REF_OPEN, type TaskLine } from '$lib/logic/notes/noteTaskRefs';
import { dropDraft, keepDraft, localDrafts, textHash } from './draftJournal';
import { pictureBytes } from './pictures';

export interface NoteUiState {
	loaded: boolean;
	missing: boolean;
	saveFailed: boolean;
	note: Note | null;
	/** The text as it is being written (ahead of the database by a moment). */
	body: string;
}

const SAVE_DELAY = 350;

/**
 * One note's page (ui/notes/NoteViewModel.kt): what is written is saved a moment after the last key. A note is its text:
 * its name is taken from it, or is one of its own (the date of a day's note), and is never written here.
 */
export class NoteViewModel {
	uiState = $state.raw<NoteUiState>({ loaded: false, missing: false, saveFailed: false, note: null, body: '' });

	private note: Note | null = null;
	/** What is written and not saved yet. */
	private draft: string | null = null;
	/**
	 * What [flush] is writing now, until the database has it: the page shows it (the note it has is still the one before),
	 * and if the page goes meanwhile, it goes in the journal.
	 */
	private saving: string | null = null;
	private inFlight: Promise<boolean> | null = null;
	private saveFailed = false;
	private timer: ReturnType<typeof setTimeout> | null = null;
	private dirty = false;
	private loaded = false;
	private readonly stops: (() => void)[] = [];

	constructor(
		private readonly app: AppContainer,
		readonly id: NoteId,
		/** Made just now to be written: left with nothing in it, it was never there. */
		private readonly isNew = false
	) {
		this.stops.push(
			// this note alone, with its text: never every note's
			app.notes.observeNote(id).subscribe((v) => {
				const before = this.note;
				this.note = v;
				this.loaded = true;
				// while a save is underway it is the save that joins the two (SqliteNoteRepository.change)
				if (before && v && this.saving == null) this.rebase(before.body, v.body);
				this.compute();
			})
		);
		// the page going out of sight (a tab closed, another in front) writes down what isn't saved, then saves it
		if (typeof window !== 'undefined') {
			const hidden = () => this.leaving();
			const visibility = () => document.visibilityState === 'hidden' && this.leaving();
			window.addEventListener('pagehide', hidden);
			document.addEventListener('visibilitychange', visibility);
			this.stops.push(() => {
				window.removeEventListener('pagehide', hidden);
				document.removeEventListener('visibilitychange', visibility);
			});
		}
	}

	async dispose() {
		this.stops.forEach((s) => s());
		this.journal();
		if ((await this.finishEditing()) && this.isNew) await this.dropIfEmpty();
	}

	/** Gone for good, not to the trash, when it has no text, no name of its own and no task. */
	private async dropIfEmpty() {
		const n = await first(this.app.notes.observeNote(this.id));
		if (!n || n.body.trim() !== '' || n.type === 'template' || !hasAutoTitle(n)) return;
		if ((await first(this.app.tasks.observeNoteTasks(this.id))).length > 0) return;
		const entry = await this.app.notes.delete(this.id);
		if (entry != null) await this.app.trash.forget(entry);
	}

	/**
	 * The page may be about to go: what is written and not yet in the database goes in the journal (draftJournal.ts),
	 * at once, and the save starts without waiting for the 350 ms.
	 */
	private leaving() {
		this.journal();
		void this.flush();
	}

	private journal() {
		const n = this.note;
		const body = this.draft ?? this.saving;
		if (!n || body == null) return;
		// A tab can close after the first save lands but before the last keys reach SQLite.
		const pending = this.saving == null ? undefined : this.written(n, this.saving);
		keepDraft(localDrafts(), this.id, {
			...this.written(n, body), baseTitle: n.title, baseBody: textHash(n.body), base: n.body, at: Date.now(),
			pending: pending && { title: pending.title, hash: textHash(pending.body) }
		});
	}

	/** Note [n] with the text [body]: a name taken from the text follows it. */
	private written(n: Note, body: string): { title: string; body: string } {
		return { title: titleFollowingText(n, { title: n.title, body }), body };
	}

	/**
	 * The text being written started from [base]; the note's is now [text], changed elsewhere meanwhile (another tab, the
	 * sync): the two are joined, and what is written goes on from there. The editor takes in only what differs.
	 */
	private rebase(base: string, text: string) {
		if (this.draft != null) this.draft = mergeText(base, this.draft, text);
	}

	setBody(body: string) {
		this.draft = body;
		this.dirty = true;
		if (this.timer) clearTimeout(this.timer);
		this.timer = setTimeout(() => void this.flush(), SAVE_DELAY);
		this.compute();
	}

	/** Leaving the editor: what was written is saved, and its #tags and &project settle. */
	async finishEditing() {
		if (!(await this.flush())) return false;
		if (this.dirty && this.draft == null) {
			this.dirty = false;
			await this.app.notes.commit(this.id);
		}
		return true;
	}

	/** Serialize writes: a later one never writes an older text back over the last keys. */
	async flush(): Promise<boolean> {
		if (this.timer) clearTimeout(this.timer);
		this.timer = null;
		while (this.inFlight) {
			if (!(await this.inFlight)) return false;
		}
		const n = this.note;
		const body = this.draft;
		if (!n || body == null) return true;
		this.draft = null;
		this.saving = body;
		this.inFlight = this.save(n, body).finally(() => {
			this.inFlight = null;
			this.saving = null;
			this.compute();
		});
		return this.inFlight;
	}

	private async save(n: Note, body: string): Promise<boolean> {
		const written = this.written(n, body);
		try {
			const saved = await this.app.notes.update({ ...n, ...written }, n);
			if (saved) {
				if (this.note) this.note = { ...this.note, title: saved.title, body: saved.body };
				// changed elsewhere in the meantime, it was saved joined with that: the keys typed since go on from there
				this.rebase(body, saved.body);
				this.saveFailed = false;
				dropDraft(localDrafts(), this.id, written);
				return true;
			}
		} catch {
			// A refused write has the same recovery path as a missing acknowledgement.
		}
		this.draft ??= body;
		if (this.note) this.rebase(n.body, this.note.body);
		this.saveFailed = true;
		this.journal();
		return false;
	}

	/** The note as saved, with what is written in it: what a command on the note starts from. */
	private async settled(): Promise<Note | null> {
		return (await this.flush()) ? first(this.app.notes.observeNote(this.id)) : null;
	}

	private choosing: Promise<unknown> = Promise.resolve();

	/** Runs [change] once the choice before it is saved: two quick ones are both kept. */
	private inTurn<T>(change: () => Promise<T>): Promise<T> {
		const done = this.choosing.then(change);
		this.choosing = done.catch(() => {});
		return done;
	}

	async delete(): Promise<number | null> {
		if (!(await this.flush())) return null;
		this.draft = null;
		this.dirty = false;
		dropDraft(localDrafts(), this.id);
		return this.app.notes.delete(this.id);
	}

	private async projectsIn(n: Note) {
		return (await first(this.app.projects.observeProjects())).filter((p) => p.space === n.space);
	}

	/** Puts the note in [project], in place of the one it was in; null for none. */
	setProject(project: ProjectId | null): Promise<void> {
		return this.inTurn(async () => {
			const n = await this.settled();
			if (!n) return;
			const here = await this.projectsIn(n);
			const chosen = here.find((p) => p.id === project);
			if (project != null && !chosen) return;
			await this.app.notes.update({ ...n, ...(chosen ? inProject(n, chosen, here) : inNoProject(n, here)) }, n);
		});
	}

	/**
	 * Moves the note to [space], out of its project, with the tasks linked to it. How many went with it (their
	 * subtasks apart), and what puts all of it back; null when it didn't move.
	 */
	setSpace(space: SpaceId): Promise<{ tasks: number; undo: () => Promise<void> } | null> {
		return this.inTurn(async () => {
			const n = await this.settled();
			const moved = n && (await this.app.notes.moveToSpace(n.id, space));
			if (!moved) return null;
			const undo = async () => {
				const now = await first(this.app.notes.observeNote(this.id));
				if (now?.space !== space) return;
				await this.app.notes.update({ ...now, space: n.space, projectId: n.projectId, tags: [...new Set([...n.tags, ...now.tags])] }, now);
				if (moved.length > 0) await this.app.tasks.restore(moved);
			};
			return { tasks: moved.filter((t) => t.noteId === n.id).length, undo: () => this.inTurn(undo) };
		});
	}

	/** Puts the note in the project of its space called [name], made if there is none; false when there is no room for it. */
	addProject(name: string): Promise<boolean> {
		return this.inTurn(async () => {
			const n = await this.settled();
			if (!n) return true;
			const project = await this.app.projects.ensure(n.space, name);
			if (project) await this.app.notes.update({ ...n, ...inProject(n, project, await this.projectsIn(n)) }, n);
			return project != null;
		});
	}

	/** Tasks of the lines from [from] to [to] of [text], linked to the note; the lines stay. What there is to say about it. */
	async makeTasks(text: string, from: number, to: number): Promise<string | null> {
		const lines = taskLinesIn(text, from, to);
		if (lines.length === 0) return 'Write something to do on the line first';
		const made = await this.linkTasks(lines);
		return !made ? null : made.length === 0 ? 'Already linked to this note' : made.length === 1 ? `Task made: “${made[0].title}”` : `${made.length} tasks made`;
	}

	/** A task written among the linked ones; false when it wasn't made. */
	async addLinkedTask(words: string): Promise<boolean> {
		return words.trim() !== '' && ((await this.linkTasks([{ words: words.trim(), done: false, source: '' }]))?.length ?? 0) > 0;
	}

	/** In the note's space, its first project and its tags; one the note has already isn't made again. */
	private async linkTasks(lines: TaskLine[]): Promise<Task[] | null> {
		const n = await this.settled();
		if (!n) return null;
		const [settings, linked] = await Promise.all([first(this.app.settings.observeSettings()), first(this.app.tasks.observeNoteTasks(this.id))]);
		const known = new Set(linked.map((t) => t.title.trim().toLowerCase()));
		const made: Task[] = [];
		for (const l of lines) {
			const parsed = parseTask(l.source === '' ? l.words : plainText(l.words), this.app.clock.now(), settings.dayParts).toTask(n.space);
			const key = parsed.title.trim().toLowerCase();
			if (key === '' || known.has(key)) continue;
			known.add(key);
			made.push(await this.app.tasks.add({ ...parsed, noteId: n.id, projectId: n.projectId, done: l.done, source: l.source, tags: capTags([...parsed.tags, ...n.tags]) }));
		}
		return made;
	}

	/** The note as a Markdown file; in a zip with its pictures, if any. */
	async exportFile(): Promise<SavedFile | null> {
		const n = await this.settled();
		if (!n) return null;
		// the tasks of its blocks can be any, attached to other notes
		const tasks = n.body.includes(TASK_REF_OPEN) ? await first(this.app.tasks.observeTasks()) : [];
		const { bundleNote } = await import('$lib/data/transfer/NoteBundle');
		return bundleNote(noteFileName(n, 'md'), noteExport(n, tasks, null, 'md'), (file) => pictureBytes(this.app, n.space, file));
	}

	private scheduled = false;

	/** A burst of changes (a save and its echo) draws once. */
	private compute() {
		if (this.scheduled) return;
		this.scheduled = true;
		queueMicrotask(() => {
			this.scheduled = false;
			if (!this.loaded) return;
			const n = this.note;
			this.uiState = n
				? { loaded: true, missing: false, saveFailed: this.saveFailed, note: n, body: this.draft ?? this.saving ?? n.body }
				: { ...this.uiState, loaded: true, missing: true, note: null };
		});
	}
}
