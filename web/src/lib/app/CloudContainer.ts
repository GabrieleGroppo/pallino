import { BlobTransfer } from '$lib/data/blobs/BlobTransfer';
import { cachedPicture } from '$lib/data/blobs/PictureCache';
import { CloudSession, browserLock } from '$lib/data/account/CloudSession';
import { LocalStorageVault } from '$lib/data/account/SessionVault';
import { CloudApi, type Registration } from '$lib/data/account/remote/CloudApi';
import { failed, ok, type CloudAccount, type CloudResult } from '$lib/data/account/CloudAccount';
import { StateFlow, first, type Flow } from '$lib/data/Flow';
import type { Database } from '$lib/data/local/Database';
import { LiveQuery } from '$lib/data/local/LiveQuery';
import { VersionsApi, type NoteVersion } from '$lib/data/notes/remote/VersionsApi';
import { BlobsApi } from '$lib/data/blobs/remote/BlobsApi';
import { KEY_KINDS, type ApiKey, type KeyAccess, type KeyKind, type KeyOffer } from '$lib/data/keys/ApiKey';
import { ApiKeysApi, type KeyDto, type KeyGrantDto } from '$lib/data/keys/remote/ApiKeysApi';
import type { SettingsRepository } from '$lib/data/settings/SettingsRepository';
import { ContentSync, type SyncResult } from '$lib/data/sync/ContentSync';
import type { SharedSpace, SyncState } from '$lib/data/sync/local/SqliteSyncStore';
import { workerSyncStore } from '$lib/data/sync/local/WorkerSyncStore';
import { listen } from '$lib/data/sync/remote/EventStream';
import { SharingApi, type Invitation, type InvitationPreview, type Member } from '$lib/data/sync/remote/SharingApi';
import { SyncApi, type ServerCapabilities } from '$lib/data/sync/remote/SyncApi';
import { KeepInSync, OFF, type SyncStatus } from '$lib/logic/sync/KeepInSync';

/*
 * Pallino Cloud in the web app (the app's PallinoApp, for its cloud part): one session, one engine and one
 * coordinator, wired once. The server is the page's origin: pallino-cloud serves the app next to its API. Only the tab
 * that holds the database runs the sync; the others hear how it goes over a BroadcastChannel and ask it to sync now.
 */

export interface CloudContainer {
	/** Signed in, out, or the session ended. */
	observeAccount(): Flow<CloudAccount>;
	/** How the sync goes, in whichever tab runs it. */
	observeStatus(): Flow<SyncStatus>;
	/** What waits to go and what the account refused. */
	observeState(): Flow<SyncState>;
	/** How each space here is shared on the account. */
	observeSharing(): Flow<SharedSpace[]>;
	capabilities(): Promise<ServerCapabilities | null>;
	signIn(login: string, password: string): Promise<CloudResult<void>>;
	register(r: Registration): Promise<CloudResult<void>>;
	/** Signs out: the data stays here, and goes as new to the next account. */
	signOut(): Promise<void>;
	deleteAccount(password: string): Promise<CloudResult<void>>;
	changePassword(current: string, next: string): Promise<CloudResult<void>>;
	/** Asks for the link to a new password, by email; [login] is a username or an email, and may have no account. */
	forgotPassword(login: string): Promise<CloudResult<void>>;
	/** Chooses the password with the [secret] of that link. Every session of the account ends, one here too. */
	resetPassword(secret: string, next: string): Promise<CloudResult<void>>;
	syncNow(): Promise<void>;
	invite(spaceId: string): Promise<CloudResult<Invitation>>;
	members(spaceId: string): Promise<CloudResult<Member[]>>;
	removeMember(spaceId: string, memberId: string): Promise<CloudResult<void>>;
	leave(spaceId: string): Promise<CloudResult<void>>;
	preview(secret: string): Promise<CloudResult<InvitationPreview>>;
	join(secret: string, name: string): Promise<CloudResult<void>>;
	versions(noteId: string): Promise<CloudResult<NoteVersion[]>>;
	version(noteId: string, versionId: string): Promise<CloudResult<NoteVersion>>;
	restoreVersion(noteId: string, versionId: string): Promise<CloudResult<void>>;
	/**
	 * Picture [file] ("<sha256>.webp") of a note of space [spaceId], from the account: null when the space there hasn't
	 * it yet (on its way from another device), or isn't on the account.
	 */
	picture(spaceId: string, file: string): Promise<CloudResult<Blob | null>>;
	/** What API keys the server offers; null signed out or on a server without them. */
	keyOffer(): Promise<KeyOffer | null>;
	/** The spaces here a key can be given: those on the account. */
	keySpaces(): Promise<string[]>;
	/** The account's API keys, newest first. */
	keys(): Promise<CloudResult<ApiKey[]>>;
	/** A new key with what it may do, and its secret, shown once: the server keeps only its fingerprint. */
	createKey(name: string, expiresAt: string | null, access: KeyAccess, password: string): Promise<CloudResult<{ key: ApiKey; secret: string }>>;
	/** Renames key [id] ([name]), or gives it [access] on the spaces here with the [password]; its other spaces stay. */
	editKey(id: string, change: { name?: string; access?: KeyAccess; password?: string }): Promise<CloudResult<ApiKey>>;
	revokeKey(id: string): Promise<CloudResult<void>>;
}

/** The kinds of the server's names that this app knows, in its order. */
const isKind = (k: string): k is KeyKind => (KEY_KINDS as string[]).includes(k);

/** [dto] with its spaces named as in this browser ([local]: the account's id, in lower case, to this browser's). */
function keyFrom(dto: KeyDto, local: Map<string, string>): ApiKey {
	const access: KeyAccess = {};
	let otherSpaces = 0;
	for (const g of dto.grants) {
		const here = local.get(g.space_id.toLowerCase());
		if (!here) {
			otherSpaces++;
			continue;
		}
		const kinds: KeyAccess[string] = {};
		for (const [k, actions] of Object.entries(g.actions)) if (isKind(k) && actions.length > 0) kinds[k] = actions;
		if (Object.keys(kinds).length > 0) access[here] = kinds;
	}
	return { id: dto.id, name: dto.name, createdAt: dto.created_at, expiresAt: dto.expires_at, lastUsedAt: dto.last_used_at, expired: dto.expired, access, otherSpaces };
}

type Broadcast = { type: 'status'; status: SyncStatus } | { type: 'sync-now' } | { type: 'ask-status' };

const DATA_TABLES = ['spaces', 'projects', 'notes', 'note_bodies', 'note_tags', 'tasks', 'task_tags', 'task_reminders', 'meta'];
const SYNC_TABLES = ['space_sync', 'project_sync', 'note_sync', 'task_sync'];

export function cloudContainer(db: Database, settings: SettingsRepository, server = location.origin): CloudContainer {
	const api = new CloudApi();
	const syncApi = new SyncApi();
	const sharingApi = new SharingApi();
	const versionsApi = new VersionsApi();
	const blobsApi = new BlobsApi();
	const keysApi = new ApiKeysApi();
	/** The spaces here that are on the account: this browser's id to the account's, and back (in lower case). */
	const onAccount = async () => {
		const shared = await store.sharing();
		return { remote: new Map(shared.map((s) => [s.spaceId, s.remoteId])), local: new Map(shared.map((s) => [s.remoteId.toLowerCase(), s.spaceId])) };
	};
	/** [access] as the account names it; null when a space of it isn't on the account (yet). */
	const grantsOf = (access: KeyAccess, remote: Map<string, string>): KeyGrantDto[] | null => {
		const out: KeyGrantDto[] = [];
		for (const [space, kinds] of Object.entries(access)) {
			const actions = Object.fromEntries(Object.entries(kinds).filter(([, a]) => (a ?? []).length > 0)) as Record<string, string[]>;
			if (Object.keys(actions).length === 0) continue;
			const id = remote.get(space);
			if (!id) return null;
			out.push({ space_id: id, actions });
		}
		return out;
	};
	const notOnAccount = failed<never>({ kind: 'rejected', status: 0, code: 'not_on_account', message: 'A space reaches your account at the next sync: try again in a moment.' });
	const session = new CloudSession(api, new LocalStorageVault(), browserLock);
	const store = workerSyncStore(db);
	let known: { server: string; value: ServerCapabilities } | null = null;
	const capabilities = async (): Promise<ServerCapabilities | null> => {
		if (known?.server === server) return known.value;
		const r = await syncApi.capabilities(server);
		if (!r.ok) return null;
		known = { server, value: r.value };
		return r.value;
	};
	const engine = new ContentSync(session, syncApi, store, capabilities);
	const pictures = new BlobTransfer({
		account: () => session.account,
		authorized: (call) => session.authorized(call),
		put: (s, t, space, hash, type, picture) => blobsApi.put(s, t, space, hash, type, picture),
		capabilities,
		store,
		picture: cachedPicture
	});
	const status = new StateFlow<SyncStatus>(OFF, (a, b) => JSON.stringify(a) === JSON.stringify(b));
	const channel = typeof BroadcastChannel !== 'undefined' ? new BroadcastChannel('pallino-sync') : null;
	let keeper: KeepInSync | null = null;

	/** The account's name and the one in Profile, the same (the app's SyncProfile); the server's wins when both changed. */
	const syncProfile = async () => {
		const a = session.account;
		if (a.kind !== 'signedIn') return;
		const remote = await session.authorized((s, t) => api.me(s, t));
		if (!remote.ok) return;
		const local = await first(settings.observeSettings());
		const synced = a.profile;
		const same = (p: { firstName: string; lastName: string }, f: string, l: string) => p.firstName === f.trim() && p.lastName === l.trim();
		const remoteChanged = !same(remote.value, synced.firstName, synced.lastName);
		const localChanged = !same(synced, local.firstName, local.lastName);
		if (remoteChanged || !localChanged) {
			session.profileSeen(remote.value);
			if (!same(remote.value, local.firstName, local.lastName)) await settings.update((x) => ({ ...x, firstName: remote.value.firstName, lastName: remote.value.lastName }));
		} else if (local.firstName.trim() !== '' && local.lastName.trim() !== '') {
			const updated = await session.authorized((s, t) => api.updateProfile(s, t, { firstName: local.firstName, lastName: local.lastName }));
			if (updated.ok) session.profileSeen(updated.value);
		}
	};

	/** The pictures added here go: a moment after one is in a note, after each sync, and again later when they couldn't. */
	let sending: ReturnType<typeof setTimeout> | null = null;
	const sendPictures = (ms: number) => {
		if (sending) clearTimeout(sending);
		sending = setTimeout(() => {
			sending = null;
			void pictures.transfer().then(
				(r) => r === 'retry' && session.account.kind === 'signedIn' && sendPictures(60_000),
				(e) => console.error('Pallino: the pictures were not sent', e)
			);
		}, ms);
	};

	db.onLeader(() => {
		db.onChange((tables) => {
			if (session.account.kind === 'signedIn' && (tables.has('note_attachments') || tables.has('attachments'))) sendPictures(1_000);
		});
		keeper = new KeepInSync({
			account: session.observe(),
			currentAccount: () => session.account,
			sync: () => engine.sync(),
			pending: () => engine.pending(),
			cursor: () => store.cursor(),
			afterSync: async () => {
				sendPictures(0);
				await syncProfile();
			},
			listen: async (onEvent, signal) => {
				const t = await session.token();
				if (!t.ok) {
					onEvent({ kind: 'lost' });
					// an ended session: nothing to listen to until a sign-in
					await new Promise((r) => setTimeout(r, t.error.kind === 'sessionEnded' ? 60_000 : 5_000));
					return;
				}
				await listen(t.value.server, t.value.token, onEvent, signal);
			},
			onLocalChange: (listener) => db.onChange((tables) => listener(tables)),
			onWake: (listener) => {
				const visible = () => document.visibilityState === 'visible' && listener();
				window.addEventListener('online', listener);
				document.addEventListener('visibilitychange', visible);
				return () => {
					window.removeEventListener('online', listener);
					document.removeEventListener('visibilitychange', visible);
				};
			}
		});
		keeper.status.subscribe((s) => {
			status.value = s;
			channel?.postMessage({ type: 'status', status: s } satisfies Broadcast);
		});
		keeper.start();
	});
	if (channel) {
		channel.onmessage = (e: MessageEvent<Broadcast>) => {
			const m = e.data;
			if (m.type === 'status' && !keeper) status.value = m.status;
			else if (m.type === 'sync-now' && keeper) void keeper.now();
			else if (m.type === 'ask-status' && keeper) channel.postMessage({ type: 'status', status: keeper.status.value } satisfies Broadcast);
		};
		channel.postMessage({ type: 'ask-status' } satisfies Broadcast);
	}

	const state = new LiveQuery<SyncState>(db, [...DATA_TABLES, ...SYNC_TABLES], () => store.state());
	const sharing = new LiveQuery<SharedSpace[]>(db, ['space_sync', 'spaces', 'meta'], () => store.sharing());
	const remoteOf = async (spaceId: string) => (await store.sharing()).find((s) => s.spaceId === spaceId) ?? null;
	const asVoid = <T>(r: CloudResult<T>): CloudResult<void> => (r.ok ? ok(undefined) : r);
	const kick = () => (keeper ? void keeper.now() : channel?.postMessage({ type: 'sync-now' } satisfies Broadcast));

	return {
		observeAccount: () => session.observe(),
		observeStatus: () => status,
		observeState: () => state,
		observeSharing: () => sharing,
		capabilities,
		async signIn(login, password) {
			const r = await api.login(server, login, password);
			if (!r.ok) return r;
			session.start(server, r.value);
			// the account's name is the one Profile shows from now on
			const p = r.value.profile;
			if (p.firstName) await settings.update((x) => ({ ...x, firstName: p.firstName, lastName: p.lastName }));
			return ok(undefined);
		},
		async register(r) {
			const made = await api.register(server, r);
			if (!made.ok) return made;
			return this.signIn(r.email, r.password);
		},
		async signOut() {
			await session.authorized((s, t) => api.logout(s, t));
			session.forget();
			await store.forget();
		},
		async deleteAccount(password) {
			const r = await session.authorized((s, t) => api.deleteAccount(s, t, password));
			if (!r.ok) return r;
			session.forget();
			await store.forget();
			return ok(undefined);
		},
		forgotPassword: (login) => api.forgotPassword(server, login),
		resetPassword: (secret, next) => api.resetPassword(server, secret, next),
		async changePassword(current, next) {
			const r = await session.authorized((s, t) => api.changePassword(s, t, current, next));
			if (!r.ok) return r;
			// every session ends with it: this one starts again with the new password
			const a = session.account;
			if (a.kind === 'signedIn') {
				const again = await api.login(server, a.profile.email, next);
				if (again.ok) session.start(server, again.value);
			}
			return ok(undefined);
		},
		async syncNow() {
			if (keeper) await keeper.now();
			else kick();
		},
		async invite(spaceId) {
			const s = await remoteOf(spaceId);
			if (!s) return failed({ kind: 'rejected', status: 0, code: 'not_synced', message: 'This space isn’t on the account yet: sync first.' });
			if (s.role !== 'owner') return failed({ kind: 'rejected', status: 403, code: 'forbidden', message: 'Only the owner of a space invites to it.' });
			// the owner is in the space by its username until named: the others see the name of the profile instead
			const own = s.members.find((m) => m.id === s.membershipId);
			const a = session.account;
			const name = a.kind === 'signedIn' ? `${a.profile.firstName} ${a.profile.lastName}`.trim().slice(0, 100) : '';
			if (own && s.membershipId && own.name === s.owner && name !== '') {
				await session.authorized((sv, t) => sharingApi.rename(sv, t, s.remoteId, s.membershipId!, name));
			}
			return session.authorized((sv, t) => sharingApi.invite(sv, t, s.remoteId));
		},
		async members(spaceId) {
			const s = await remoteOf(spaceId);
			if (!s) return ok([]);
			return session.authorized((sv, t) => sharingApi.members(sv, t, s.remoteId));
		},
		async removeMember(spaceId, memberId) {
			const s = await remoteOf(spaceId);
			if (!s) return ok(undefined);
			const r = await session.authorized((sv, t) => sharingApi.remove(sv, t, s.remoteId, memberId));
			if (r.ok) kick();
			return r;
		},
		async leave(spaceId) {
			const s = await remoteOf(spaceId);
			if (!s || !s.membershipId) return failed({ kind: 'rejected', status: 0, code: 'not_shared', message: 'This space isn’t shared with you.' });
			const r = await session.authorized((sv, t) => sharingApi.remove(sv, t, s.remoteId, s.membershipId!));
			if (r.ok) kick();
			return r;
		},
		preview: (secret) => session.authorized((sv, t) => sharingApi.preview(sv, t, secret)),
		async join(secret, name) {
			const r = await session.authorized((sv, t) => sharingApi.accept(sv, t, secret, name));
			if (r.ok) await this.syncNow();
			return asVoid(r);
		},
		versions: (noteId) => session.authorized((sv, t) => versionsApi.list(sv, t, noteId)),
		version: (noteId, versionId) => session.authorized((sv, t) => versionsApi.get(sv, t, noteId, versionId)),
		async restoreVersion(noteId, versionId) {
			const r = await session.authorized((sv, t) => versionsApi.restore(sv, t, noteId, versionId));
			if (r.ok) await this.syncNow();
			return r;
		},
		async keyOffer() {
			if (session.account.kind !== 'signedIn') return null;
			const agent = (await capabilities())?.agent;
			if (!agent) return null;
			const actions: KeyOffer['actions'] = {};
			for (const k of KEY_KINDS) if (agent.actions[k]?.length) actions[k] = agent.actions[k];
			return { maxKeys: agent.keys, actions };
		},
		async keySpaces() {
			return [...(await onAccount()).remote.keys()];
		},
		async keys() {
			const { local } = await onAccount();
			const r = await session.authorized((sv, t) => keysApi.list(sv, t));
			return r.ok ? ok(r.value.map((k) => keyFrom(k, local))) : r;
		},
		async createKey(name, expiresAt, access, password) {
			const { remote, local } = await onAccount();
			const grants = grantsOf(access, remote);
			if (!grants) return notOnAccount;
			const r = await session.authorized((sv, t) => keysApi.create(sv, t, { name: name.trim(), password, expires_at: expiresAt, grants }));
			return r.ok ? ok({ key: keyFrom(r.value, local), secret: r.value.secret ?? '' }) : r;
		},
		async editKey(id, change) {
			const { remote, local } = await onAccount();
			const body: { name?: string; password?: string; grants?: KeyGrantDto[] } = {};
			if (change.name != null) body.name = change.name.trim();
			if (change.access) {
				const mine = grantsOf(change.access, remote);
				if (!mine) return notOnAccount;
				// the grants on spaces not in this browser stay: read from the key as the account has it now
				const now = await session.authorized((sv, t) => keysApi.list(sv, t));
				if (!now.ok) return now;
				const key = now.value.find((k) => k.id.toLowerCase() === id.toLowerCase());
				if (!key) return failed({ kind: 'rejected', status: 404, code: 'not_found', message: 'This key isn’t on the account any more.' });
				body.grants = [...mine, ...key.grants.filter((g) => !local.has(g.space_id.toLowerCase()))];
				body.password = change.password ?? '';
			}
			const r = await session.authorized((sv, t) => keysApi.edit(sv, t, id, body));
			return r.ok ? ok(keyFrom(r.value, local)) : r;
		},
		revokeKey: (id) => session.authorized((sv, t) => keysApi.revoke(sv, t, id)),
		async picture(spaceId, file) {
			if (session.account.kind !== 'signedIn') return ok(null);
			const caps = await capabilities();
			if (caps?.blobs === false) return ok(null);
			const s = await remoteOf(spaceId);
			if (!s) return ok(null);
			return session.authorized((sv, t) => blobsApi.get(sv, t, s.remoteId, file.split('.')[0]));
		}
	};
}

export type { SyncResult };
