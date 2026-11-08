import type { SpaceId } from '$lib/data/ids';

export interface ImportSummary {
	tasks: number;
	notes: number;
	spaces: number;
}

/** Whole data in and out: backups and note files. */
export interface TransferRepository {
	/** A full backup's JSON, settings included. */
	exportBackup(): Promise<string>;
	/** Replaces everything with a backup (the demo keeps this computer's preferences). */
	restoreBackup(text: string): Promise<ImportSummary>;
	/** Every note as its own .pallino file, in a zip. */
	exportNotes(): Promise<Uint8Array>;
	/** Notes from .md, .markdown, .txt, .pallino files or zips of them, into [space]; returns how many. */
	importNotes(files: { name: string; bytes: Uint8Array }[], space: SpaceId): Promise<number>;
	/** Erases everything: a new start, with Personal alone. */
	eraseAll(): Promise<void>;
}
