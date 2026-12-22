import type { TaskRepository } from '$lib/data/tasks/TaskRepository';
import { taskRefOf, withRefUnlinked } from '$lib/logic/notes/noteTaskRefs';
import { newNoteId, type NoteId, type SpaceId } from '$lib/data/ids';
import { LiveQuery } from '$lib/data/local/LiveQuery';
import { noteHints, taskHints, type LocalStore } from '$lib/data/local/LocalStore';
import { deleteNote, insertNote, noteEdited, updateNote } from '$lib/data/local/codecs';
import { SEARCH_INDEX, type SqlValue } from '$lib/data/local/protocol';
import type { ProjectRepository } from '$lib/data/projects/ProjectRepository';
import type { NoteContent } from '$lib/logic/notes/NoteFilters';
import { tickedTodo } from '$lib/logic/notes/noteLists';
import { autoTitle, followedH1, leadingH1Title, noteProjectToken, stripProjects, writtenTags } from '$lib/logic/notes/NoteLanguage';
import type { NoteHit } from '$lib/logic/search/Search';
import type { Snippet } from '$lib/logic/search/snippet';
import { fillTemplateDates } from '$lib/logic/notes/templates';
import { projectNameFrom } from '$lib/logic/tasks/TaskLanguage';
import { noteTypeOf, type NewNote, type Note } from '../Note';
import type { NoteRepository } from '../NoteRepository';

/**
 * What the search index is asked for [word]: every three characters of it in a row ("budget": bud, udg, dge, get).
 * null for a word too short to have any: only the texts tell.
 */
function trigramMatch(word: string): string | null {
	const chars = [...word];
	const trigrams = new Set<string>();
	for (let i = 0; i + 3 <= chars.length; i++) trigrams.add(chars.slice(i, i + 3).join(''));
	return trigrams.size === 0 ? null : [...trigrams].map((t) => `"${t.replaceAll('"', '""')}"`).join(' AND ');
}

/** The text of note [id] (an SQL expression): in note_bodies, '' while it has none. */
const bodyOf = (id: string) => `coalesce((SELECT body FROM note_bodies WHERE note_id = ${id}), '')`;

/** The text a search reads for a note: its title, text and #tags, as Search.kt joins them. */
const HAY = `m.title || ' ' || ${bodyOf('m.id')} || ' ' || coalesce((SELECT group_concat('#' || tag, ' ') FROM note_tags WHERE note_id = m.id), '')`;

/** How many times a write tries again when another got there first: more than any page, tab and sync can do together. */
const MOST_ROUNDS = 100;

/** The change from [old] to [note], made to the note as it is [now]. */
async function joined(old: Note, note: Note, now: Note): Promise<Note> {
	const { mergeText } = await import('$lib/logic/notes/mergeText');
	const pick = <K extends keyof Note>(key: K): Note[K] => (note[key] === old[key] ? now[key] : note[key]);
	return {
		...now,
		body: mergeText(old.body, note.body, now.body),
		title: pick('title'),
		pinned: pick('pinned'),
		archived: pick('archived'),
		type: pick('type'),
		// a project is of its space: the two go together
		...(note.space === old.space && note.projectId === old.projectId ? {} : { space: note.space, projectId: note.projectId }),
		tags: note.tags.join('\n') === old.tags.join('\n') ? now.tags : [...new Set([...now.tags.filter((t) => note.tags.includes(t) || !old.tags.includes(t)), ...note.tags])]
	};
}

/**
 * The notes, in Room's tables, with the web's "edited at" beside them. The worker adds three functions for the
 * queries that read every text (db.worker.ts): pallino_has (a word in a text, in any case), pallino_content (a
 * checklist filter) and pallino_snippet (a search result's excerpt).
 */
export class SqliteNoteRepository implements NoteRepository {
	/** The tasks, for a task's block ticked in a note (set once both are made: each needs the other). */
	tasks: Pick<TaskRepository, 'toggle'> | null = null;

	constructor(
		private readonly store: LocalStore,
		private readonly projects: ProjectRepository
	) {}

	observeNoteHeaders() {
		return this.store.noteHeaders;
	}

	observeNote(id: NoteId) {
		return this.store.note(id);
	}

	observeNoteCounts() {
		return this.store.noteCounts;
	}

	observeContentMatches(content: NoteContent) {
		const db = this.store.db;
		return new LiveQuery(
			db,
			['notes', 'note_bodies'],
			async () => {
				const { rows } = await db.query(
					"SELECT n.id FROM notes n JOIN note_bodies b ON b.note_id = n.id WHERE n.type != 'template' AND pallino_content(b.body, ?)",
					[content]
				);
				return new Set(rows.map((r) => r[0] as NoteId));
			},
			undefined,
			false
		);
	}

	observeEdits() {
		return this.store.edits;
	}

	async search(words: string[], space: SpaceId | null, limit: number): Promise<NoteHit[]> {
		const db = this.store.db;
		// until the index is complete (made the first time, or again after a restore) the texts alone tell
		const indexed = (await db.query("SELECT 1 FROM web_meta WHERE key = 'search' AND value = ?", [SEARCH_INDEX])).rows.length > 0;
		const where = ["m.type != 'template'"];
		const bind: SqlValue[] = [];
		if (space) {
			where.push('m.space_id = ?');
			bind.push(space);
		}
		// the notes that can have a word: every three characters of it in their title or text (the index), or in a tag
		for (const w of words) {
			const match = indexed ? trigramMatch(w) : null;
			if (!match) continue;
			where.push(
				"(m.rowid IN (SELECT rowid FROM web_note_search WHERE web_note_search MATCH ?) OR EXISTS (SELECT 1 FROM note_tags g WHERE g.note_id = m.id AND pallino_has('#' || g.tag, ?)))"
			);
			bind.push(match, w);
		}
		// then their text, in the order the results are shown, until there are [limit]
		for (const w of words) {
			where.push(`pallino_has(${HAY}, ?)`);
			bind.push(w);
		}
		const { rows } = await db.query(
			`SELECT n.id, n.space_id, n.title, n.type, n.archived, n.pinned, pallino_snippet(${bodyOf('n.id')}, ?)
			 FROM (SELECT m.rowid AS hit, m.archived AS a, m.position AS pos FROM notes m INDEXED BY web_notes_by_position
			       WHERE ${where.join(' AND ')} ORDER BY m.archived, m.position LIMIT ?) h
			 JOIN notes n ON n.rowid = h.hit ORDER BY h.a, h.pos`,
			[words.join(' '), ...bind, limit]
		);
		return rows.map((r) => ({
			id: r[0] as NoteId,
			space: r[1] as SpaceId,
			title: String(r[2]),
			type: noteTypeOf(r[3] as string),
			archived: r[4] === 1,
			pinned: r[5] === 1,
			snippet: JSON.parse(String(r[6] ?? 'null')) as Snippet | null
		}));
	}

	private find(id: NoteId): Promise<Note | null> {
		return this.store.readNote(id);
	}

	/**
	 * [note] settled: the #tags written in its title and text as its tags, an &project as its project (the word then
	 * leaves the text).
	 */
	private async settled(note: Note): Promise<Note> {
		let n: Note = { ...note, tags: writtenTags(note.tags, note.title, note.body) };
		const token = noteProjectToken(`${n.title}\n${n.body}`);
		if (token) {
			const project = await this.projects.ensure(n.space, projectNameFrom(token));
			// a new project beyond the space's ten isn't made: "&name" stays in the text
			if (!project) return n;
			const body = stripProjects(n.body);
			const h1 = leadingH1Title(body);
			const nextTitle = h1 ?? (n.title === 'New note' ? autoTitle(body) : stripProjects(n.title) || n.title);
			n = { ...n, projectId: project.id, body, title: nextTitle };
		}
		return n;
	}

	async add(note: NewNote): Promise<Note> {
		const body = note.body.replace(/\r\n?/g, '\n').trimEnd();
		const base: Note = {
			...note,
			id: newNoteId(),
			body,
			title: note.title.trim() || autoTitle(body),
			tags: note.tags ?? [],
			createdAt: new Date(this.store.clock.nowMs()).toISOString()
		};
		const n = await this.settled(base);
		await this.store.write([...insertNote(n), noteEdited(n.id, this.store.clock.nowMs())], noteHints([n.id], true));
		return n;
	}

	/** Saves a separate reusable Markdown copy; the source note and its linked tasks stay as they are (DataEditor.kt). */
	async saveAsTemplate(id: NoteId): Promise<Note | null> {
		const source = await this.find(id);
		if (!source || source.type === 'template') return null;
		return this.add({ ...this.copyOf(source), type: 'template' });
	}

	/** Each use gets a new id and independent text, with the template's space, project and tags (DataEditor.kt). */
	async useTemplate(id: NoteId): Promise<Note | null> {
		const source = await this.find(id);
		if (!source || source.type !== 'template') return null;
		const now = this.store.clock.now();
		return this.add({ ...this.copyOf(source), type: 'note', title: fillTemplateDates(source.title, now), body: fillTemplateDates(source.body, now) });
	}

	private copyOf(n: Note): NewNote {
		return { space: n.space, title: n.title, body: n.body, pinned: false, projectId: n.projectId, type: n.type, archived: false, tags: [...n.tags] };
	}

	async update(note: Note, before?: Note): Promise<Note | null> {
		const old = before ?? (await this.find(note.id));
		return old && this.change(note, old);
	}

	/**
	 * What [note] changes of [old] is written, if the note is still [old]. If it isn't (another tab, the sync, a task
	 * renamed in its text), the same change is made to the note as it is now: its text joined with the one there, the rest
	 * of it only where [note] changed it. Nobody's change is lost: it is never written over a note that isn't the one read,
	 * however many times it takes (each one is a write of someone else's that got there first).
	 */
	private async change(note: Note, old: Note): Promise<Note | null> {
		for (let round = 0; round < MOST_ROUNDS; round++) {
			// A leading "# H1" gives the title, unless the note was renamed away from it; otherwise once a note has a
			// non-placeholder title it stays stable.
			const h1 = followedH1(old.title, old.body, note.body);
			let title = note.title.trim();
			if (h1 != null && note.title === old.title) title = h1;
			else if (title === '' || (title === 'New note' && note.title === old.title && note.body !== old.body)) title = autoTitle(note.body);
			const n = title === note.title ? note : { ...note, title };
			const edited = n.body !== old.body || n.title !== old.title ? this.store.clock.nowMs() : undefined;
			const { changes } = await this.store.write(updateNote(n, edited, old), noteHints([n.id]));
			if (changes > 0) return n;
			const now = await this.find(note.id);
			if (!now) return null;
			note = await joined(old, note, now);
			old = now;
		}
		// whoever writes keeps the text, and tries again (NoteViewModel, recoverDrafts)
		throw new Error('The note keeps changing');
	}

	async commit(id: NoteId): Promise<void> {
		// written meanwhile, it is the note as it is now that settles
		for (let round = 0; round < MOST_ROUNDS; round++) {
			const n = await this.find(id);
			if (!n) return;
			const settled = await this.settled(n);
			if (JSON.stringify(settled) === JSON.stringify(n)) return;
			const { changes } = await this.store.write(updateNote(settled, undefined, n), noteHints([id]));
			if (changes > 0) return;
		}
	}

	async setPinned(id: NoteId, pinned: boolean): Promise<void> {
		await this.store.write([{ sql: 'UPDATE notes SET pinned = ? WHERE id = ?', bind: [pinned ? 1 : 0, id] }], noteHints([id]));
	}

	async archive(id: NoteId, archived: boolean): Promise<void> {
		await this.store.write([{ sql: "UPDATE notes SET archived = ? WHERE id = ? AND type != 'template'", bind: [archived ? 1 : 0, id] }], noteHints([id]));
	}

	async delete(id: NoteId): Promise<number | null> {
		const n = await this.find(id);
		if (!n) return null;
		const [linked, before] = await Promise.all([
			this.store.readTasks('t.note_id = ?', [id]),
			this.store.db.query('SELECT COUNT(*) FROM notes WHERE position < (SELECT position FROM notes WHERE id = ?)', [id])
		]);
		const { id: entry, statement } = await this.store.trashEntry({
			label: `${n.type === 'template' ? 'Template' : 'Note'} “${n.title}”`,
			tasks: [],
			taskIndex: 0,
			notes: [n],
			noteIndex: Number(before.rows[0][0]),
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

	async toggleTodo(note: Note, line: number): Promise<void> {
		// a task's block ticks its task; one whose task isn't here any more becomes the to-do it reads as, ticked
		const ref = taskRefOf(note.body.split('\n')[line] ?? '', line);
		if (ref) {
			const tasks = await this.store.tasks.current();
			if (tasks.some((t) => t.id === ref.id)) return void (await this.tasks?.toggle(ref.id));
			const body = withRefUnlinked(note.body, ref.id, true);
			await this.change({ ...note, body }, note);
			return;
		}
		// from the text the page shows, written at once; if the saved text has changed meanwhile, from that one
		for (const shown of [true, false]) {
			const n = shown ? note : await this.find(note.id);
			if (!n) return;
			// in a list that keeps them there (done-last), a ticked item goes to the bottom
			const body = tickedTodo(n.body, line);
			if (body === n.body) return;
			const { changes } = await this.store.write(
				[
					{ sql: 'UPDATE note_bodies SET body = ? WHERE note_id = ? AND body = ?', bind: [body, n.id, n.body] },
					{ sql: 'INSERT OR REPLACE INTO web_note_edits (note_id, edited_at) SELECT ?, ? WHERE changes() > 0', bind: [n.id, this.store.clock.nowMs()] }
				],
				noteHints([n.id])
			);
			if (changes > 0) return;
		}
	}
}
