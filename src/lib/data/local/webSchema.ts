import type { Database } from '@sqlite.org/sqlite-wasm';
import { contentMatches, type NoteContent } from '$lib/logic/notes/NoteFilters';
import { noteStats } from '$lib/logic/notes/noteStats';
import { snippet } from '$lib/logic/search/snippet';
import { notePreviewSql } from './notePreview';
import { SEARCH_INDEX } from './protocol';

/*
 * What the web keeps in the database beside Room's schema (db.worker.ts sets it up when it opens the file): its own
 * tables, the notes' search index and the functions the notes' queries call.
 */

/**
 * Web-only tables, next to Room's (never one of Room's names): when a note was last edited, for its footer; the start
 * of each note's text, for the lists (below); and what the worker keeps for itself (web_meta: which of the things it
 * makes are complete).
 */
const WEB_TABLES = [
	'CREATE TABLE IF NOT EXISTS `web_note_edits` (`note_id` TEXT NOT NULL, `edited_at` INTEGER NOT NULL, PRIMARY KEY(`note_id`))',
	'CREATE TABLE IF NOT EXISTS `web_meta` (`key` TEXT NOT NULL, `value` TEXT NOT NULL, PRIMARY KEY(`key`))',
	'CREATE TABLE IF NOT EXISTS `web_note_previews` (`note_id` TEXT NOT NULL, `preview` TEXT NOT NULL, PRIMARY KEY(`note_id`)) WITHOUT ROWID'
];

/*
 * The lists without the text. A note's columns after its text (pinned, type, archived…) are stored after it, and a
 * text of a few KB runs over several pages: reading them from the table reads the whole text, 15 MB for 3,000 notes of
 * someone who writes. These indices hold what the lists and counts read (NOTE_HEADER_SELECT, the counts of
 * LocalStore), so those queries never touch the rows; the start of the text is in web_note_previews, kept by triggers.
 */
const WEB_INDICES = [
	'CREATE INDEX IF NOT EXISTS `web_notes_list` ON `notes` (`position`, `id`, `space_id`, `title`, `pinned`, `project_id`, `type`, `archived`, `created_at`)',
	// a search goes through the notes in the order it shows them (archived last, pinned first) and stops when it has enough
	'CREATE INDEX IF NOT EXISTS `web_notes_found` ON `notes` (`archived`, `pinned` DESC, `position`, `type`, `space_id`, `project_id`, `id`)',
	'CREATE INDEX IF NOT EXISTS `web_tasks_open` ON `tasks` (`done`, `space_id`, `project_id`)'
];
/** What web_meta says under 'previews' once web_note_previews has every note: a change to the previews changes it. */
const PREVIEWS = 'previews-1';
const PREVIEW_TRIGGERS = [
	`CREATE TRIGGER IF NOT EXISTS web_note_previews_insert AFTER INSERT ON notes BEGIN INSERT OR REPLACE INTO web_note_previews (note_id, preview) VALUES (new.id, ${notePreviewSql('new')}); END`,
	`CREATE TRIGGER IF NOT EXISTS web_note_previews_update AFTER UPDATE OF body, type ON notes WHEN old.body IS NOT new.body OR old.type IS NOT new.type
	 BEGIN INSERT OR REPLACE INTO web_note_previews (note_id, preview) VALUES (new.id, ${notePreviewSql('new')}); END`,
	'CREATE TRIGGER IF NOT EXISTS web_note_previews_delete AFTER DELETE ON notes BEGIN DELETE FROM web_note_previews WHERE note_id = old.id; END'
];

/**
 * The web's tables, indices and previews, beside Room's schema (which must exist). The previews are made the first
 * time, from every note's text: once, when a database from before them is opened. After Room's migrations
 * ([migrated]) the previews and the search index are made again: a table rebuilt by a migration loses its triggers,
 * and its rows may have new rowids.
 */
export function setUpWebSchema(db: Database, migrated = false) {
	db.transaction(() => {
		for (const q of WEB_TABLES) db.exec(q);
		for (const q of WEB_INDICES) db.exec(q);
		if (migrated) db.exec("DELETE FROM web_meta WHERE key IN ('previews', 'search')");
		if (db.selectValue("SELECT value FROM web_meta WHERE key = 'previews'") === PREVIEWS) {
			for (const t of PREVIEW_TRIGGERS) db.exec(t);
			return;
		}
		for (const name of ['insert', 'update', 'delete']) db.exec(`DROP TRIGGER IF EXISTS web_note_previews_${name}`);
		for (const t of PREVIEW_TRIGGERS) db.exec(t);
		db.exec('DELETE FROM web_note_previews');
		db.exec(`INSERT INTO web_note_previews (note_id, preview) SELECT id, ${notePreviewSql('notes')} FROM notes`);
		db.exec({ sql: "INSERT OR REPLACE INTO web_meta (key, value) VALUES ('previews', ?)", bind: [PREVIEWS] });
	});
}

/*
 * The search index of the notes: FTS5 with the trigram tokenizer, so that a word is found inside others as Search.kt
 * finds it ("udge" in "budget"), in any case. It keeps only which notes have each three characters in a row (no copy of
 * the text, no positions: about a tenth of the text's size), by the note's rowid: the notes that have all of a word's
 * are the only ones whose text a search reads (SqliteNoteRepository.search). Triggers keep it as the notes change;
 * the first time, the worker makes it a few notes at a time.
 */
const SEARCH_TABLE =
	"CREATE VIRTUAL TABLE IF NOT EXISTS web_note_search USING fts5(title, body, tokenize = 'trigram', content = '', contentless_delete = 1, detail = none)";
const SEARCH_TRIGGERS = [
	'CREATE TRIGGER IF NOT EXISTS web_note_search_insert AFTER INSERT ON notes BEGIN INSERT OR REPLACE INTO web_note_search (rowid, title, body) VALUES (new.rowid, new.title, new.body); END',
	'CREATE TRIGGER IF NOT EXISTS web_note_search_delete AFTER DELETE ON notes BEGIN DELETE FROM web_note_search WHERE rowid = old.rowid; END',
	`CREATE TRIGGER IF NOT EXISTS web_note_search_update AFTER UPDATE OF title, body ON notes WHEN old.title IS NOT new.title OR old.body IS NOT new.body
	 BEGIN DELETE FROM web_note_search WHERE rowid = old.rowid; INSERT OR REPLACE INTO web_note_search (rowid, title, body) VALUES (new.rowid, new.title, new.body); END`
];

/**
 * What the notes' queries call (SqliteNoteRepository): they read every text, and the text stays here.
 * - pallino_has(text, word): [word] (in lower case) is in [text], in any case, as Search.kt compares;
 * - pallino_content(body, filter): the note's to-dos match a checklist filter (NoteFilters);
 * - pallino_snippet(body, words): a search result's excerpt, as JSON (null when no word is in the text).
 */
export function addFunctions(db: Database) {
	const text = (v: unknown) => (v == null ? '' : String(v));
	const options = { arity: 2, deterministic: true } as const;
	db.createFunction('pallino_has', (_ctx, hay, word) => (text(hay).toLowerCase().includes(text(word)) ? 1 : 0), options);
	db.createFunction('pallino_content', (_ctx, body, filter) => (contentMatches(text(filter) as NoteContent, noteStats(text(body))) ? 1 : 0), options);
	db.createFunction('pallino_snippet', (_ctx, body, words) => JSON.stringify(snippet(text(body), text(words).split(' '))), options);
}

/**
 * The search index as it should be: kept by its triggers once complete. When it is missing or of another kind it is
 * made again, empty, with its triggers (every change from now on is in it): true, and [indexNotes] adds the notes
 * already there.
 */
export function prepareSearchIndex(db: Database): boolean {
	if (searchIndexComplete(db)) {
		db.exec(SEARCH_TABLE);
		for (const t of SEARCH_TRIGGERS) db.exec(t);
		return false;
	}
	dropSearchIndex(db);
	db.transaction(() => {
		db.exec(SEARCH_TABLE);
		for (const t of SEARCH_TRIGGERS) db.exec(t);
	});
	return true;
}

/** Whether the search index has every note: until then searches read the texts. */
export function searchIndexComplete(db: Database): boolean {
	return db.selectValue("SELECT value FROM web_meta WHERE key = 'search'") === SEARCH_INDEX;
}

/** The search index taken away, until [prepareSearchIndex] makes it again: searches read the texts meanwhile. */
export function dropSearchIndex(db: Database) {
	db.transaction(() => {
		db.exec("DELETE FROM web_meta WHERE key = 'search'");
		for (const name of ['insert', 'delete', 'update']) db.exec(`DROP TRIGGER IF EXISTS web_note_search_${name}`);
		db.exec('DROP TABLE IF EXISTS web_note_search');
	});
}

/**
 * Adds the notes after rowid [after] to the search index, for about [budgetMs]: the last rowid added, or null when
 * every note is in and the index is marked complete.
 */
export function indexNotes(db: Database, after: number, budgetMs: number): number | null {
	const started = performance.now();
	let at = after;
	do {
		const last = db.selectValue('SELECT MAX(rowid) FROM (SELECT rowid FROM notes WHERE rowid > ? ORDER BY rowid LIMIT 8)', [at]);
		if (last == null) {
			db.exec({ sql: "INSERT OR REPLACE INTO web_meta (key, value) VALUES ('search', ?)", bind: [SEARCH_INDEX] });
			return null;
		}
		db.exec({
			sql: 'INSERT OR REPLACE INTO web_note_search (rowid, title, body) SELECT rowid, title, body FROM notes WHERE rowid > ? AND rowid <= ?',
			bind: [at, Number(last)]
		});
		at = Number(last);
	} while (performance.now() - started < budgetMs);
	return at;
}
