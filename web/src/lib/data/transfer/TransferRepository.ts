import type { SpaceId } from '$lib/data/ids';
import type { NoteFormat } from './NoteFiles';

export interface ImportSummary {
	tasks: number;
	notes: number;
	spaces: number;
}

/** Whole data in and out: backups and note files. */
export interface TransferRepository {
	/** A full backup's JSON, settings included. */
	exportBackup(): Promise<string>;
	/**
	 * Adds a backup to what is here, as the phone's Import does (ImportBackup.ts): spaces and projects join by name,
	 * nothing here changes or goes, nothing already here is added twice. The demo is a backup too.
	 */
	importBackup(text: string): Promise<ImportSummary>;
	/** Replaces everything with a backup (an automatic one: back to that day, preferences included). */
	restoreBackup(text: string): Promise<ImportSummary>;
	/**
	 * Every note as its own file, in a zip: Markdown for other apps, or .pallino to keep everything; and the pictures they
	 * show. One this browser hasn't is asked of [elsewhere] (the account); [missing] couldn't be had.
	 */
	exportNotes(format: NoteFormat, elsewhere?: (space: SpaceId, file: string) => Promise<Uint8Array | null>): Promise<{ bytes: Uint8Array; missing: number }>;
	/** Notes from .md, .markdown, .txt, .pallino files or zips of them, into [space]; returns how many. */
	importNotes(files: { name: string; bytes: Uint8Array }[], space: SpaceId): Promise<number>;
	/** Erases everything: a new start, with Personal alone. */
	eraseAll(): Promise<void>;
}
