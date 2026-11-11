import { strFromU8, strToU8, unzipSync, zipSync } from 'fflate';
import { newSpaceId, type SpaceId } from '$lib/data/ids';
import type { LocalStore } from '$lib/data/local/LocalStore';
import { insertNote, insertTask } from '$lib/data/local/codecs';
import type { Statement } from '$lib/data/local/protocol';
import type { NoteRepository } from '$lib/data/notes/NoteRepository';
import type { ProjectRepository } from '$lib/data/projects/ProjectRepository';
import { spaceStatements } from '$lib/data/spaces/local/SqliteSpaceRepository';
import { readBackup, writeBackup } from '../Backup';
import { isNoteFile, noteExport, noteFileName, parseNoteMarkdown, titleFromFileName, type NoteFormat } from '../NoteFiles';
import type { ImportSummary, TransferRepository } from '../TransferRepository';
import { trashedJson } from '$lib/data/trash/Trash';
import { isoDateTime } from '$lib/logic/time';
import { filterTags } from '$lib/logic/notes/NoteLanguage';

/** Every table that holds the user's data, emptied by a restore or Erase (the schema stays). */
const DATA_TABLES = ['spaces', 'people', 'projects', 'places', 'notes', 'note_tags', 'tasks', 'task_tags', 'task_reminders', 'trash', 'web_note_edits', 'space_sync', 'project_sync'];

export class SqliteTransferRepository implements TransferRepository {
	constructor(
		private readonly store: LocalStore,
		private readonly notes: NoteRepository,
		private readonly projects: ProjectRepository
	) {}

	async exportBackup(): Promise<string> {
		const s = this.store;
		const [spaces, projects, places, tasks, notes, settings, trash] = await Promise.all([
			s.spaces.current(),
			s.projects.current(),
			s.places.current(),
			s.tasks.current(),
			s.readNotes(),
			s.settings.current(),
			s.trash.current()
		]);
		return writeBackup({ spaces, projects, places, tasks, notes, settings, trash }, { today: s.clock.today() });
	}

	async restoreBackup(text: string): Promise<ImportSummary> {
		const c = readBackup(text, this.store.clock.today());
		const spaces = c.spaces.length > 0 ? c.spaces : [{ id: newSpaceId(), name: 'Personal', palette: 1, prompt: '', people: [] }];
		const statements: Statement[] = DATA_TABLES.map((t) => ({ sql: `DELETE FROM ${t}` }));
		// without settings (the demo), this computer's preferences stay
		if (c.settings) {
			statements.push({ sql: 'DELETE FROM settings' });
			for (const [k, v] of Object.entries(c.settings)) statements.push({ sql: 'INSERT INTO settings (key, value) VALUES (?, ?)', bind: [k, v] });
		}
		spaces.forEach((sp, i) => statements.push(...spaceStatements(sp, i)));
		c.projects.forEach((p, i) => statements.push({ sql: 'INSERT OR REPLACE INTO projects (id, space_id, position, name) VALUES (?, ?, ?, ?)', bind: [p.id, p.space, i, p.name] }));
		c.places.forEach((p, i) => statements.push({ sql: 'INSERT OR REPLACE INTO places (id, position, name) VALUES (?, ?, ?)', bind: [p.id, i, p.name] }));
		c.tasks.forEach((t, i) => statements.push(...insertTask(t, i)));
		// the #tags written in a note are among its tags, as the lists read them (filterTags)
		c.notes.forEach((n, i) => statements.push(...insertNote({ ...n, tags: filterTags(n) }, i)));
		for (const e of c.trash) {
			statements.push({ sql: 'INSERT OR REPLACE INTO trash (id, at, label, data) VALUES (?, ?, ?, ?)', bind: [e.id, isoDateTime(e.at), e.label, JSON.stringify(trashedJson(e))] });
		}
		await this.store.write(statements);
		return { tasks: c.tasks.length, notes: c.notes.length, spaces: spaces.length };
	}

	async exportNotes(format: NoteFormat): Promise<Uint8Array> {
		const [notes, tasks, projects] = await Promise.all([this.store.readNotes(), this.store.tasks.current(), this.store.projects.current()]);
		const files: Record<string, Uint8Array> = {};
		for (const n of notes) {
			let name = noteFileName(n, format);
			if (files[name]) name = name.slice(0, -(format.length + 1)) + `-${n.id.slice(0, 8)}.${format}`;
			const project = projects.find((p) => p.id === n.projectId)?.name ?? null;
			files[name] = strToU8(noteExport(n, tasks, project, format));
		}
		return zipSync(files, { level: 6 });
	}

	async importNotes(files: { name: string; bytes: Uint8Array }[], space: SpaceId): Promise<number> {
		const texts: { name: string; text: string }[] = [];
		for (const f of files) {
			if (/\.zip$/i.test(f.name)) {
				const entries = unzipSync(f.bytes);
				for (const [name, bytes] of Object.entries(entries)) if (!name.endsWith('/') && isNoteFile(name)) texts.push({ name, text: strFromU8(bytes) });
			} else if (isNoteFile(f.name)) texts.push({ name: f.name, text: strFromU8(f.bytes) });
		}
		let count = 0;
		for (const { name, text } of texts) {
			const imported = parseNoteMarkdown(text, titleFromFileName(name));
			const project = imported.project ? await this.projects.ensure(space, imported.project, true) : null;
			await this.notes.add({
				space,
				title: imported.title,
				body: imported.body,
				pinned: false,
				tags: imported.tags,
				projectId: project?.id ?? null,
				type: imported.type,
				archived: false
			});
			count++;
		}
		return count;
	}

	async eraseAll(): Promise<void> {
		await this.store.write([
			...DATA_TABLES.map((t) => ({ sql: `DELETE FROM ${t}` })),
			{ sql: 'DELETE FROM settings' },
			...spaceStatements({ id: newSpaceId(), name: 'Personal', palette: 1, prompt: '', people: [] }, 0)
		]);
	}
}
