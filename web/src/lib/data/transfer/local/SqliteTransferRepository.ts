import type { AttachmentRepository } from '$lib/data/attachments/AttachmentRepository';
import { imageFiles } from '$lib/logic/notes/noteImages';
import { strFromU8, unzipSync } from 'fflate';
import { newSpaceId, type SpaceId } from '$lib/data/ids';
import type { LocalStore } from '$lib/data/local/LocalStore';
import { insertNote, insertTask } from '$lib/data/local/codecs';
import type { Statement } from '$lib/data/local/protocol';
import type { NoteRepository } from '$lib/data/notes/NoteRepository';
import type { ProjectRepository } from '$lib/data/projects/ProjectRepository';
import { spaceStatements } from '$lib/data/spaces/local/SqliteSpaceRepository';
import { readBackup, writeBackup } from '../Backup';
import { planImport } from '../ImportBackup';
import { zipNotes, type ReadPicture } from '../NoteBundle';
import { isNoteFile, noteExport, noteFileName, parseNoteMarkdown, titleFromFileName, type NoteFormat } from '../NoteFiles';
import type { ImportSummary, TransferRepository } from '../TransferRepository';
import { trashedJson } from '$lib/data/trash/Trash';
import { isoDateTime } from '$lib/logic/time';
import { QUIET_OFF, QUIET_ON } from '$lib/data/local/syncMarks';
import { SYNC_META, SYNC_TABLES } from '$lib/data/sync/local/syncKeys';

/** Every table that holds the user's data, emptied by a restore or Erase (the schema stays). */
const DATA_TABLES = [
	'spaces',
	'people',
	'projects',
	'places',
	'notes',
	'note_bodies',
	'note_tags',
	'note_filter_tags',
	'note_attachments',
	'attachments',
	'tasks',
	'task_tags',
	'task_reminders',
	'trash',
	'web_note_edits'
];

/**
 * What a restore or Erase does to the sync with Pallino Cloud, as on the phone: it starts again (the account's comes
 * first, then what is only here goes, of unknown age), and the restored rows are nobody's change, so they leave no
 * marks (syncMarks.ts).
 */
const FORGET_SYNC: Statement[] = [
	{ sql: QUIET_ON },
	...SYNC_TABLES.map((t) => ({ sql: `DELETE FROM ${t}` })),
	{ sql: `DELETE FROM meta WHERE key IN (${SYNC_META.map(() => '?').join(', ')})`, bind: SYNC_META }
];

export class SqliteTransferRepository implements TransferRepository {
	constructor(
		private readonly store: LocalStore,
		private readonly notes: NoteRepository,
		private readonly projects: ProjectRepository,
		private readonly attachments: AttachmentRepository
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

	async importBackup(text: string): Promise<ImportSummary> {
		const s = this.store;
		const b = readBackup(text, s.clock.today());
		const [spaces, projects, places, tasks, notes, trash, settings] = await Promise.all([
			s.spaces.current(),
			s.projects.current(),
			s.places.current(),
			s.tasks.current(),
			s.readNotes(),
			s.trash.current(),
			s.settings.current()
		]);
		const onAccount = spaces.length === 1 ? (await s.db.query('SELECT 1 FROM space_sync WHERE space_id = ? AND remote_id IS NOT NULL', [spaces[0].id])).rows.length > 0 : false;
		const plan = planImport(
			{ spaces, projects, places, tasks, notes, trash: trash.length, hasUser: (settings.user_first ?? '').trim() !== '', startOnAccount: onAccount },
			b
		);
		// what is added is a change here like any other: it goes to Pallino Cloud too, as on the phone
		const statements: Statement[] = [];
		if (plan.dropSpace) statements.push({ sql: 'DELETE FROM spaces WHERE id = ?', bind: [plan.dropSpace] }, { sql: 'DELETE FROM people WHERE space_id = ?', bind: [plan.dropSpace] });
		plan.spaces.forEach((sp, i) => statements.push(...spaceStatements(sp, i)));
		for (const p of plan.projects) {
			statements.push({
				sql: 'INSERT INTO projects (id, space_id, position, name, icon) VALUES (?, ?, (SELECT COALESCE(MAX(position), -1) + 1 FROM projects), ?, ?)',
				bind: [p.id, p.space, p.name, p.icon]
			});
		}
		for (const p of plan.places) statements.push({ sql: 'INSERT INTO places (id, position, name) VALUES (?, (SELECT COALESCE(MAX(position), -1) + 1 FROM places), ?)', bind: [p.id, p.name] });
		// above what is here, in the backup's order: the last first, each at the top
		for (const n of [...plan.notes].reverse()) statements.push(...insertNote(n));
		for (const t of [...plan.tasks].reverse()) statements.push(...insertTask(t));
		if (plan.settings) {
			statements.push({ sql: 'DELETE FROM settings' });
			for (const [k, v] of Object.entries(plan.settings)) statements.push({ sql: 'INSERT INTO settings (key, value) VALUES (?, ?)', bind: [k, v] });
		}
		await s.write(statements);
		return { tasks: plan.tasks.length, notes: plan.notes.length, spaces: plan.spaces.length };
	}

	async restoreBackup(text: string): Promise<ImportSummary> {
		const c = readBackup(text, this.store.clock.today());
		const spaces = c.spaces.length > 0 ? c.spaces : [{ id: newSpaceId(), name: 'Personal', palette: 1, prompt: '', people: [] }];
		const statements: Statement[] = [...FORGET_SYNC, ...DATA_TABLES.map((t) => ({ sql: `DELETE FROM ${t}` }))];
		// without settings (the demo), this computer's preferences stay
		if (c.settings) {
			statements.push({ sql: 'DELETE FROM settings' });
			for (const [k, v] of Object.entries(c.settings)) statements.push({ sql: 'INSERT INTO settings (key, value) VALUES (?, ?)', bind: [k, v] });
		}
		spaces.forEach((sp, i) => statements.push(...spaceStatements(sp, i)));
		c.projects.forEach((p, i) => statements.push({ sql: 'INSERT OR REPLACE INTO projects (id, space_id, position, name, icon) VALUES (?, ?, ?, ?, ?)', bind: [p.id, p.space, i, p.name, p.icon] }));
		c.places.forEach((p, i) => statements.push({ sql: 'INSERT OR REPLACE INTO places (id, position, name) VALUES (?, ?, ?)', bind: [p.id, i, p.name] }));
		c.tasks.forEach((t, i) => statements.push(...insertTask(t, i)));
		c.notes.forEach((n, i) => statements.push(...insertNote(n, i)));
		for (const e of c.trash) {
			statements.push({ sql: 'INSERT OR REPLACE INTO trash (id, at, label, data) VALUES (?, ?, ?, ?)', bind: [e.id, isoDateTime(e.at), e.label, JSON.stringify(trashedJson(e))] });
		}
		statements.push({ sql: QUIET_OFF });
		await this.store.write(statements);
		return { tasks: c.tasks.length, notes: c.notes.length, spaces: spaces.length };
	}

	async exportNotes(format: NoteFormat, elsewhere?: (space: SpaceId, file: string) => Promise<Uint8Array | null>): Promise<{ bytes: Uint8Array; missing: number }> {
		const [notes, tasks, projects] = await Promise.all([this.store.readNotes(), this.store.tasks.current(), this.store.projects.current()]);
		const texts = new Map<string, string>();
		/** The pictures shown, and the spaces of the notes that show each: on the account it can be in one of them only. */
		const pictures = new Map<string, Set<SpaceId>>();
		for (const n of notes) {
			let name = noteFileName(n, format);
			if (texts.has(name)) name = name.slice(0, -(format.length + 1)) + `-${n.id.slice(0, 8)}.${format}`;
			const project = projects.find((p) => p.id === n.projectId)?.name ?? null;
			texts.set(name, noteExport(n, tasks, project, format));
			for (const file of imageFiles(n.body)) pictures.set(file, (pictures.get(file) ?? new Set()).add(n.space));
		}
		const read: ReadPicture = async (file) => {
			const here = await this.attachments.bytes(file);
			if (here || !elsewhere) return here;
			for (const space of pictures.get(file) ?? []) {
				const there = await elsewhere(space, file);
				if (there) return there;
			}
			return null;
		};
		return zipNotes(texts, [...pictures.keys()], read);
	}

	async importNotes(files: { name: string; bytes: Uint8Array }[], space: SpaceId): Promise<number> {
		const texts: { name: string; text: string }[] = [];
		for (const f of files) {
			if (/\.zip$/i.test(f.name)) {
				const entries = unzipSync(f.bytes);
				for (const [name, bytes] of Object.entries(entries)) {
					if (name.endsWith('/')) continue;
					const picture = /(?:^|\/)img\/([0-9a-f]{64}\.(?:webp|png|jpe?g|gif))$/.exec(name);
					if (picture) await this.attachments.addFile(picture[1], bytes);
					else if (isNoteFile(name)) texts.push({ name, text: strFromU8(bytes) });
				}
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
			...FORGET_SYNC,
			...DATA_TABLES.map((t) => ({ sql: `DELETE FROM ${t}` })),
			{ sql: 'DELETE FROM settings' },
			...spaceStatements({ id: newSpaceId(), name: 'Personal', palette: 1, prompt: '', people: [] }, 0),
			{ sql: QUIET_OFF }
		]);
	}
}
