import { newNoteId, type NoteId } from '$lib/data/ids';
import { noteHints, taskHints, type LocalStore } from '$lib/data/local/LocalStore';
import { deleteNote, insertNote, noteEdited, updateNote } from '$lib/data/local/codecs';
import type { ProjectRepository } from '$lib/data/projects/ProjectRepository';
import { autoTitle, hasAutoTitle, noteProjectToken, sinkDone, stripProjects, toggleTodoLine, writtenTags } from '$lib/logic/notes/NoteLanguage';
import { projectNameFrom } from '$lib/logic/tasks/TaskLanguage';
import type { NewNote, Note } from '../Note';
import type { NoteRepository } from '../NoteRepository';

/** The notes, in Room's tables, with the web's "edited at" beside them. */
export class SqliteNoteRepository implements NoteRepository {
	constructor(
		private readonly store: LocalStore,
		private readonly projects: ProjectRepository
	) {}

	observeNotes() {
		return this.store.notes;
	}

	observeEdits() {
		return this.store.edits;
	}

	private async find(id: NoteId): Promise<Note | undefined> {
		return (await this.store.notes.current()).find((n) => n.id === id);
	}

	/** [note] settled: its written #tags as its tags, an &project as its project (the word then leaves the text). */
	private async settled(note: Note): Promise<Note> {
		let n: Note = { ...note, tags: writtenTags(note.tags, note.title, note.body) };
		const token = noteProjectToken(`${n.title}\n${n.body}`);
		if (token) {
			const project = await this.projects.ensure(n.space, projectNameFrom(token));
			// a new project beyond the space's ten isn't made: "&name" stays in the text
			if (!project) return n;
			const auto = hasAutoTitle(n);
			const body = stripProjects(n.body);
			n = { ...n, projectId: project.id, body, title: auto ? autoTitle(n.type, body) : stripProjects(n.title) || n.title };
		}
		return n;
	}

	async add(note: NewNote): Promise<Note> {
		const body = note.body.replace(/\r\n?/g, '\n').trimEnd();
		const base: Note = {
			...note,
			id: newNoteId(),
			body,
			title: note.title.trim() || autoTitle(note.type, body),
			tags: note.tags ?? [],
			createdAt: new Date(this.store.clock.nowMs()).toISOString()
		};
		const n = await this.settled(base);
		await this.store.write([...insertNote(n), noteEdited(n.id, this.store.clock.nowMs())], noteHints([n.id], true));
		return n;
	}

	async update(note: Note): Promise<void> {
		const old = await this.find(note.id);
		if (!old) return;
		// a title taken from the text that the change leaves as it was follows the new text
		const n = note.title === old.title && hasAutoTitle(old) ? { ...note, title: autoTitle(note.type, note.body) } : note;
		const edited = n.body !== old.body || n.title !== old.title ? this.store.clock.nowMs() : undefined;
		await this.store.write(updateNote(n, edited), noteHints([n.id]));
	}

	async commit(id: NoteId): Promise<void> {
		const n = await this.find(id);
		if (!n) return;
		const settled = await this.settled(n);
		if (JSON.stringify(settled) !== JSON.stringify(n)) await this.store.write(updateNote(settled), noteHints([id]));
	}

	async archive(id: NoteId, archived: boolean): Promise<void> {
		const n = await this.find(id);
		if (n && n.type !== 'template' && n.archived !== archived) await this.store.write(updateNote({ ...n, archived }), noteHints([id]));
	}

	async delete(id: NoteId): Promise<number | null> {
		const notes = await this.store.notes.current();
		const n = notes.find((x) => x.id === id);
		if (!n) return null;
		const linked = (await this.store.tasks.current()).filter((t) => t.noteId === id);
		const { id: entry, statement } = await this.store.trashEntry({
			label: `${n.type === 'list' ? 'List' : n.type === 'bookmark' ? 'Bookmark' : 'Note'} “${n.title}”`,
			tasks: [],
			taskIndex: 0,
			notes: [n],
			noteIndex: Math.max(0, notes.indexOf(n)),
			projects: [],
			projectIndex: 0,
			space: null,
			relinks: linked.map((t) => ({ field: 'Note', before: id, after: null, taskId: t.id, noteId: null }))
		});
		await this.store.write(
			[statement, ...deleteNote(id), ...linked.map((t) => ({ sql: 'UPDATE tasks SET note_id = NULL WHERE id = ?', bind: [t.id] }))],
			[...noteHints([id]), ...(linked.length > 0 ? taskHints(linked.map((t) => t.id)).filter((h) => h.table === 'tasks') : [])]
		);
		return entry;
	}

	async toggleTodo(id: NoteId, line: number): Promise<void> {
		const n = await this.find(id);
		if (!n) return;
		let body = toggleTodoLine(n.body, line);
		if (body === n.body) return;
		if (n.type === 'list') body = sinkDone(body);
		await this.store.write(updateNote({ ...n, body }, this.store.clock.nowMs()), noteHints([id]));
	}
}
