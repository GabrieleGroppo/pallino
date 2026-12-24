import type { BlobStorePort } from '$lib/data/blobs/BlobTransfer';
import type { Database } from '$lib/data/local/Database';
import type { SyncStorePort } from '../ContentSync';
import type { SharedSpace, SyncState } from './SqliteSyncStore';

/*
 * The sync's store as the page reaches it: each call a message to the database worker, where SqliteSyncStore runs it
 * in one transaction (in this tab when it leads, through the leader's otherwise).
 */

export type WorkerSyncStore = SyncStorePort & {
	state(): Promise<SyncState>;
	sharing(): Promise<SharedSpace[]>;
	forget(): Promise<void>;
} & BlobStorePort;

export function workerSyncStore(db: Database): WorkerSyncStore {
	return new Proxy({} as WorkerSyncStore, {
		// not a promise itself: `then` is no call of the store
		get: (_target, name: string) => (name === 'then' ? undefined : (...args: unknown[]) => db.syncCall(name, args))
	});
}
