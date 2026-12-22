/*
 * What the page and the database worker say to each other. One worker opens SQLite (docs/WEB.md §3): queries come
 * as messages, writes are transactions, and after each transaction the worker says which tables it touched, so the
 * observed queries run again (what Room's InvalidationTracker does for the app's Flows).
 */

export type SqlValue = string | number | null | Uint8Array;

export interface Statement {
	sql: string;
	bind?: SqlValue[];
	/**
	 * It must find a row to change, or nothing of its transaction is written (its result: no changes). For a write made
	 * from what was read before: if that has changed meanwhile, whoever writes reads it again.
	 */
	must?: boolean;
}

/** A transaction left as it was: a statement that must change a row found none. */
export class NothingToChange extends Error {}

/** Which rows a write is about, when it knows: the observers can reload those alone. */
export interface ChangeHint {
	table: string;
	ids: string[];
	/** The rows are new, at the top of their list: an observer can put them there without reading the rest. */
	top?: boolean;
}

export type Request =
	| { op: 'open' }
	| { op: 'query'; sql: string; bind?: SqlValue[] }
	| { op: 'tx'; statements: Statement[]; hints?: ChangeHint[] }
	| { op: 'export' }
	/** A call of the sync's store (SqliteSyncStore), run in the worker as one transaction. */
	| { op: 'sync'; call: string; args: unknown[] };

export interface QueryResult {
	columns: string[];
	rows: SqlValue[][];
}

export interface OpenResult {
	/** Where the data is: 'opfs-sahpool' (kept), or 'memory' when the browser can't keep it (a private window). */
	storage: 'opfs-sahpool' | 'memory';
	version: number;
	sqlite: string;
	/** Whether the database had to be made: the first start on this browser. */
	created: boolean;
}

export interface TxResult {
	changes: number;
}

export type Response = { id: number; ok: true; result: unknown } | { id: number; ok: false; error: string };

/** After a transaction: the tables it wrote, and the rows when the caller said which. */
export interface Changed {
	type: 'changed';
	tables: string[];
	hints?: ChangeHint[];
}

export type WorkerMessage = Response | Changed;

/**
 * The search index of the notes' text (web_note_search, made by the worker): what web_meta says under 'search' once it
 * is complete. A change to how it is made changes the name, and the worker makes it again.
 */
export const SEARCH_INDEX = 'trigrams-3';
