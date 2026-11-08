import type { Flow } from '$lib/data/Flow';
import type { Trashed } from './Trash';

/** What has been deleted in the last 30 days. */
export interface TrashRepository {
	/** The trash, newest first. */
	observeTrash(): Flow<Trashed[]>;
	/** Puts an entry back, with the links the deletion took; false when there is no such entry. */
	restore(id: number): Promise<boolean>;
	/** Deletes one entry for good. */
	forget(id: number): Promise<void>;
	empty(): Promise<void>;
}
