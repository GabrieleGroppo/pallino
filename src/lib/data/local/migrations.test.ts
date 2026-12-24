import { readFileSync } from 'node:fs';
import { join } from 'node:path';
import { describe, expect, it } from 'vitest';
import { MIGRATIONS, ORDER_STEP } from './migrations';
import { prepare } from './schema';
import { addFunctions } from './webSchema';
import { SCHEMA_VERSION } from './schema.generated';
import { rows, sqlite3 } from './testing/memoryDb';

/* Room's migrations as the web runs them, checked against Room's exported schemas (schema/room/<n>.json). */

interface Field {
	columnName: string;
	notNull: boolean;
	defaultValue?: string;
}
interface Entity {
	tableName: string;
	createSql: string;
	fields: Field[];
	indices?: { createSql: string }[];
}

function room(version: number): Entity[] {
	return JSON.parse(readFileSync(join(process.cwd(), 'schema', 'room', `${version}.json`), 'utf8')).database.entities;
}

type Db = Awaited<ReturnType<typeof open7>>;

async function open7() {
	const s = await sqlite3();
	const db = new s.oo1.DB(':memory:', 'c');
	for (const e of room(7)) {
		db.exec(e.createSql.replaceAll('${TABLE_NAME}', e.tableName));
		for (const i of e.indices ?? []) db.exec(i.createSql.replaceAll('${TABLE_NAME}', e.tableName));
	}
	db.exec('CREATE TABLE room_master_table (id INTEGER PRIMARY KEY, identity_hash TEXT)');
	db.exec('PRAGMA user_version = 7');
	addFunctions(db);
	return db;
}

/** Each table of [version] has the columns Room says, with their NOT NULL and defaults, and nothing else of Room's. */
function expectSchema(db: Db, version: number) {
	const tables = new Set(rows<{ name: string }>(db, "SELECT name FROM sqlite_master WHERE type = 'table'").map((r) => r.name));
	for (const e of room(version)) {
		expect(tables.has(e.tableName), `${e.tableName} at ${version}`).toBe(true);
		const info = rows<{ name: string; notnull: number; dflt_value: string | null }>(db, `PRAGMA table_info(\`${e.tableName}\`)`);
		expect(
			info.map((c) => [c.name, c.notnull === 1, c.dflt_value ?? undefined]),
			`${e.tableName} at ${version}`
		).toEqual(e.fields.map((f) => [f.columnName, f.notNull === true, f.defaultValue ?? undefined]));
	}
}

describe('migrations', () => {
	it('take a database of 7 to each version as Room has it', async () => {
		const db = await open7();
		for (let v = 7; v < SCHEMA_VERSION; v++) {
			db.transaction(() => MIGRATIONS[v].forEach((q) => db.exec(q)));
			expectSchema(db, v + 1);
		}
	});

	it('keep what was there: texts in note_bodies, the order of the lists, the links that point somewhere', async () => {
		const db = await open7();
		db.exec(`INSERT INTO spaces (id, position, name, palette, prompt) VALUES ('s', 0, 'Personal', 1, '');
			INSERT INTO notes (id, space_id, position, title, body, pinned, project_id, type, archived, created_at)
			  VALUES ('n1', 's', -1, 'First', 'Body one', 1, NULL, 'note', 0, NULL), ('n2', 's', 0, 'Second', '', 0, NULL, 'list', 1, '2026-11-01T10:00:00Z');
			INSERT INTO note_tags (note_id, position, tag) VALUES ('n1', 0, 'idee'), ('gone', 0, 'orphan');
			INSERT INTO tasks (id, space_id, position, title, description, due_day, time, deadline_day, deadline_time, priority, duration_minutes,
			  who, location, done, started, note_id, parent_id, project_id, recurrence, habit, source)
			  VALUES ('t1', 's', 2, 'Task', '', NULL, '', NULL, '', 4, NULL, '', '', 0, 0, 'n1', 'missing', NULL, NULL, '{}', ''),
			         ('t2', 's', 1, 'Other', '', NULL, '', NULL, '', 4, NULL, '', '', 0, 0, 'nope', NULL, NULL, NULL, '{}', '');`);
		const result = prepare(db);
		expect(result.migratedFrom).toBe(7);
		expect(Number(db.selectValue('PRAGMA user_version'))).toBe(SCHEMA_VERSION);
		expectSchema(db, SCHEMA_VERSION);
		expect(rows(db, 'SELECT note_id, body FROM note_bodies ORDER BY note_id')).toEqual([
			{ note_id: 'n1', body: 'Body one' },
			{ note_id: 'n2', body: '' }
		]);
		expect(rows(db, 'SELECT id, position FROM notes ORDER BY position')).toEqual([
			{ id: 'n1', position: -ORDER_STEP },
			{ id: 'n2', position: 0 }
		]);
		expect(rows(db, 'SELECT id, note_id, parent_id FROM tasks ORDER BY position')).toEqual([
			{ id: 't2', note_id: null, parent_id: null },
			{ id: 't1', note_id: 'n1', parent_id: null }
		]);
		expect(rows(db, 'SELECT note_id, tag FROM note_tags')).toEqual([{ note_id: 'n1', tag: 'idee' }]);
		// a list is a note since 17
		expect(rows(db, 'SELECT id, type FROM notes ORDER BY id')).toEqual([
			{ id: 'n1', type: 'note' },
			{ id: 'n2', type: 'note' }
		]);
		// migrated quietly: nothing of it is a change to send (rows without bookkeeping go as of unknown age)
		expect(rows(db, 'SELECT * FROM note_sync')).toEqual([]);
	});

	it('give the projects there are the icon their name suggests', async () => {
		const db = await open7();
		db.exec(`INSERT INTO spaces (id, position, name, palette, prompt) VALUES ('s', 0, 'Personal', 1, '');
			INSERT INTO projects (id, space_id, position, name) VALUES ('p1', 's', 0, 'Exams'), ('p2', 's', 1, 'Misc');`);
		prepare(db);
		expect(rows(db, 'SELECT id, icon FROM projects ORDER BY position')).toEqual([
			{ id: 'p1', icon: 'school' },
			{ id: 'p2', icon: '' }
		]);
	});

	it('refuse a database from a newer Pallino without touching it', async () => {
		const s = await sqlite3();
		const db = new s.oo1.DB(':memory:', 'c');
		db.exec(`PRAGMA user_version = ${SCHEMA_VERSION + 1}`);
		expect(() => prepare(db)).toThrow(/newer Pallino/);
	});
});
