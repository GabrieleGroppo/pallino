import type { CloudAccount, CloudResult } from '$lib/data/account/CloudAccount';
import type { ServerCapabilities } from '$lib/data/sync/remote/SyncApi';
import { pictureType } from '$lib/logic/notes/noteImages';

/** A picture to upload: its [file] ("<hash>.webp"), the space here and its id on the account. */
export interface BlobItem {
	space: string;
	remoteSpace: string;
	file: string;
}

/** What the account said of a picture sent: it has it, or won't take it ([code]). */
export type BlobUpload = { kind: 'stored' } | { kind: 'refused'; code: string };

/** The pictures of the notes as the sync's store knows them (SqliteSyncStore, the app's BlobStore). */
export interface BlobStorePort {
	uploads(): Promise<BlobItem[]>;
	pictureHeld(item: BlobItem): Promise<void>;
	pictureRefused(item: BlobItem, why: string): Promise<void>;
	pictureAway(item: BlobItem): Promise<void>;
}

export interface BlobTransferDeps {
	account: () => CloudAccount;
	authorized<T>(call: (server: string, token: string) => Promise<CloudResult<T>>): Promise<CloudResult<T>>;
	put(server: string, token: string, space: string, hash: string, type: string, picture: Blob): Promise<CloudResult<BlobUpload>>;
	capabilities(): Promise<ServerCapabilities | null>;
	store: BlobStorePort;
	/** Picture [file], if this browser has it. */
	picture(file: string): Promise<Blob | null>;
}

const TYPES = new Set(['image/webp', 'image/png', 'image/jpeg', 'image/gif']);

/**
 * Sends to the account the pictures added in this browser (the app's CloudBlobRepository), outside the sync's rounds: a
 * note is synced with or without them, and better with them there before anyone opens it. One transfer at a time. Says
 * whether it is worth trying again later (no network, a server that doesn't answer).
 */
export class BlobTransfer {
	private running: Promise<'done' | 'retry'> | null = null;
	private again = false;

	constructor(private readonly deps: BlobTransferDeps) {}

	transfer(): Promise<'done' | 'retry'> {
		// one asked for while another goes starts when it ends: a picture added meanwhile isn't left behind
		if (this.running) {
			this.again = true;
			return this.running;
		}
		this.running = (async () => {
			let result: 'done' | 'retry';
			do {
				this.again = false;
				result = await this.once();
			} while (this.again && result === 'done');
			return result;
		})().finally(() => {
			this.running = null;
			this.again = false;
		});
		return this.running;
	}

	private async once(): Promise<'done' | 'retry'> {
		const { deps } = this;
		if (deps.account().kind !== 'signedIn') return 'done';
		const items = await deps.store.uploads();
		if (items.length === 0) return 'done';
		const abilities = await deps.capabilities();
		if (!abilities) return 'retry';
		if (!abilities.blobs) return 'done';
		for (const item of items) {
			const picture = await deps.picture(item.file);
			if (!picture) {
				// the browser let it go: the account's to give, if another device has it
				await deps.store.pictureAway(item);
				continue;
			}
			const type = pictureType(item.file);
			if (!TYPES.has(type) || picture.size > abilities.limits.blobBytes) {
				await deps.store.pictureRefused(item, TYPES.has(type) ? 'blob_too_large' : 'unsupported_media_type');
				continue;
			}
			const r = await deps.authorized((server, token) => deps.put(server, token, item.remoteSpace, item.file.split('.')[0], type, picture));
			if (!r.ok) return r.error.kind === 'sessionEnded' ? 'done' : 'retry';
			if (r.value.kind === 'stored') await deps.store.pictureHeld(item);
			else await deps.store.pictureRefused(item, r.value.code);
		}
		return 'done';
	}
}
