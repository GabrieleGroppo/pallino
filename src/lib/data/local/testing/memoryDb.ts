import sqlite3InitModule, { type Database, type Sqlite3Static } from '@sqlite.org/sqlite-wasm';
import { prepare } from '../schema';

/*
 * SQLite in memory, for the tests that run in Node (Vitest): the same WebAssembly build the worker uses, so the SQL,
 * the migrations and the triggers are tried for real.
 */

let sqlite: Promise<Sqlite3Static> | null = null;

export function sqlite3(): Promise<Sqlite3Static> {
	sqlite ??= sqlite3InitModule();
	return sqlite;
}

/** An empty database of the newest schema, as the worker makes it on a first start. */
export async function memoryDb(): Promise<Database> {
	const s = await sqlite3();
	const db = new s.oo1.DB(':memory:', 'c');
	prepare(db);
	return db;
}

/** The rows of [sql] as objects. */
export function rows<T = Record<string, unknown>>(db: Database, sql: string, bind?: unknown[]): T[] {
	return db.exec({ sql, bind: bind as never, rowMode: 'object', returnValue: 'resultRows' }) as T[];
}

/** [statements] in one transaction, as the worker runs them. */
export function run(db: Database, statements: { sql: string; bind?: unknown[] }[]) {
	db.transaction(() => {
		for (const s of statements) db.exec({ sql: s.sql, bind: (s.bind ?? undefined) as never });
	});
}
