import type { Database } from '@sqlite.org/sqlite-wasm';
import { MIGRATIONS } from './migrations';
import { IDENTITY_HASH, SCHEMA_VERSION, SETUP, TABLES } from './schema.generated';
import { QUIET_TABLE, SYNC_MARKS } from './syncMarks';

/*
 * The database as the web opens it: Room's schema (made, or migrated one version at a time as the app does), the
 * web's own tables beside it, and the triggers that mark changes for the sync. The worker calls [prepare] once per
 * opening; the tests call it on a database in memory.
 */

/** Web-only tables, next to Room's (never one of Room's names): when a note was last edited, for its footer. */
export const WEB_TABLES = ['CREATE TABLE IF NOT EXISTS `web_note_edits` (`note_id` TEXT NOT NULL, `edited_at` INTEGER NOT NULL, PRIMARY KEY(`note_id`))'];

export interface Prepared {
	/** Whether the database had to be made: the first start on this browser. */
	created: boolean;
	/** The version it had, when a migration took it to this one. */
	migratedFrom: number | null;
}

/**
 * Makes or migrates the schema of [db] and sets up what each opening needs. A database from a newer Pallino is
 * refused, never touched.
 */
export function prepare(db: Database): Prepared {
	db.exec('PRAGMA foreign_keys = OFF; PRAGMA temp_store = MEMORY;');
	const version = Number(db.selectValue('PRAGMA user_version') ?? 0);
	let created = false;
	let migratedFrom: number | null = null;
	if (version === 0) {
		created = true;
		db.transaction(() => {
			for (const t of TABLES) {
				db.exec(t.create);
				for (const i of t.indices) db.exec(i);
			}
			for (const q of SETUP) db.exec(q);
			for (const q of WEB_TABLES) db.exec(q);
			db.exec(`PRAGMA user_version = ${SCHEMA_VERSION}`);
		});
	} else if (version < SCHEMA_VERSION) {
		migratedFrom = version;
		// Room's migrations, one version at a time, as the app runs them: all of them or none
		db.transaction(() => {
			for (let v = version; v < SCHEMA_VERSION; v++) {
				const step = MIGRATIONS[v];
				if (!step) throw new Error(`No migration from database version ${v}`);
				for (const sql of step) db.exec(sql);
			}
			db.exec(`INSERT OR REPLACE INTO room_master_table (id, identity_hash) VALUES (42, '${IDENTITY_HASH}')`);
			for (const q of WEB_TABLES) db.exec(q);
			db.exec(`PRAGMA user_version = ${SCHEMA_VERSION}`);
		});
	} else if (version > SCHEMA_VERSION) {
		throw new Error(`The data here is from a newer Pallino (database ${version}, this one knows ${SCHEMA_VERSION}): reload to update.`);
	} else {
		for (const q of WEB_TABLES) db.exec(q);
	}
	db.exec(QUIET_TABLE);
	// a quiet transaction that didn't end (it can't: it is part of the transaction) leaves nothing behind
	db.exec('DELETE FROM temp.sync_quiet');
	for (const t of SYNC_MARKS) db.exec(t);
	return { created, migratedFrom };
}
