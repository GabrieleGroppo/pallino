import type { CloudAccount, CloudError, CloudResult } from '$lib/data/account/CloudAccount';
import type { SqliteSyncStore } from './local/SqliteSyncStore';
import { PROTOCOL_1, type ServerCapabilities } from './remote/SyncApi';
import {
	sendableTasks,
	type LocalSpaces,
	type PendingNote,
	type PendingTask,
	type RemoteSpace,
	type SyncDelta,
	type SyncRequest
} from './SyncExchange';

/*
 * The sync between this browser and its Pallino Cloud account (the app's CloudContentSyncRepository): what is here
 * (the store, in the database worker) and what the account has (the API), as whoever the session says is signed in.
 * One sync at a time. The rules are the app's, so that the two converge on the same account:
 *
 * - with nothing to send, a sync first asks only where the account is: with nothing new that is all, one request and
 *   nothing read or written here; otherwise its answer is the round's first page, and is applied;
 * - a round goes in pages with the same `since`, the cursor moves only when a page is applied, and at the end of it;
 * - the first sync with an account brings everything before anything is sent;
 * - what goes is in the order the account wants it: projects, notes, tasks without a parent, subtasks; each request
 *   within the account's limits; a note's text rests 15 s after the last change before it goes;
 * - another history of the account (its server restored) starts everything again, once, nothing here touched.
 */

type Store = Pick<
	SqliteSyncStore,
	| 'account'
	| 'cursor'
	| 'initialized'
	| 'epoch'
	| 'pending'
	| 'reset'
	| 'startKinds'
	| 'declarePictures'
	| 'forAccount'
	| 'readSpaces'
	| 'assignSpaces'
	| 'prepareProjects'
	| 'prepareNotes'
	| 'prepareTasks'
	| 'apply'
>;

/** The store as the page reaches it: the same calls, each a message to the worker. */
export type SyncStorePort = { [K in keyof Store]: (...args: Parameters<Store[K]>) => Promise<ReturnType<Store[K]>> };

export interface SessionPort {
	readonly account: CloudAccount;
	authorized<T>(call: (server: string, token: string) => Promise<CloudResult<T>>): Promise<CloudResult<T>>;
}

export interface SyncApiPort {
	sync(server: string, token: string, request: SyncRequest): Promise<CloudResult<SyncDelta>>;
	spaces(server: string, token: string): Promise<CloudResult<RemoteSpace[]>>;
}

export type SyncResult = { kind: 'synced' } | { kind: 'notSignedIn' } | { kind: 'failed'; error: CloudError };

/** How long a note's text rests before it goes: while it is being written, the account would get every pause. */
export const TEXT_QUIET_MS = 15_000;

/** The keys a server takes (future ones too); one this browser has that isn't, say from a backup, stays here. */
const ICON_KEY = /^[a-z][a-z0-9_-]{0,31}$/;
const iconToSend = (icon: string) => (icon === '' || ICON_KEY.test(icon) ? icon : undefined);

const keepsNotes = (c: ServerCapabilities) => c.protocol >= 2 && c.kinds.includes('note');
const keepsTasks = (c: ServerCapabilities) => keepsNotes(c) && c.kinds.includes('task');

/** The account as the store names it: the server and the account's immutable id. */
export function accountKey(account: CloudAccount): string | null {
	return account.kind === 'signedIn' ? `${account.server}|${account.profile.id || account.profile.email}` : null;
}

/** The notes of [all] that go in one request: in order, up to [room] writes and about [budget] bytes (one bigger goes alone). */
function batch(all: PendingNote[], room: number, budget: number): PendingNote[] {
	let bytes = 0;
	const out: PendingNote[] = [];
	for (const n of all) {
		if (out.length >= room || (out.length > 0 && bytes + n.bytes > budget)) break;
		out.push(n);
		bytes += n.bytes;
	}
	return out;
}

/** The tasks of [all] that go with the notes [notes]: parents first, each with what it points to there or before it. */
function batchTasks(all: PendingTask[], notes: Set<string>, room: number, budget: number): PendingTask[] {
	let bytes = 0;
	const out: PendingTask[] = [];
	const going = new Set<string>();
	for (const t of sendableTasks(all, notes)) {
		if (out.length >= room || (out.length > 0 && bytes + t.bytes > budget)) break;
		if (t.waitsForParent != null && !going.has(t.waitsForParent)) continue;
		out.push(t);
		going.add(t.id);
		bytes += t.bytes;
	}
	return out;
}

export class ContentSync {
	private running: Promise<SyncResult> | null = null;

	constructor(
		private readonly session: SessionPort,
		private readonly api: SyncApiPort,
		private readonly store: SyncStorePort,
		private readonly capabilities: () => Promise<ServerCapabilities | null>,
		private readonly now: () => number = () => Date.now()
	) {}

	/** Whether something here waits to go, for what this server keeps. */
	async pending(): Promise<boolean> {
		const c = (await this.capabilities()) ?? PROTOCOL_1;
		return this.store.pending(keepsNotes(c), keepsTasks(c));
	}

	/**
	 * A sync. One already running is waited for, and then a new one runs: what changed meanwhile goes too, as the
	 * app's Mutex does.
	 */
	sync(): Promise<SyncResult> {
		if (this.running) return this.running.then(() => this.sync());
		this.running = this.once().finally(() => {
			this.running = null;
		});
		return this.running;
	}

	get busy(): boolean {
		return this.running != null;
	}

	private async once(): Promise<SyncResult> {
		const who = this.session.account;
		const key = accountKey(who);
		if (key == null) return { kind: 'notSignedIn' };
		const still = () => accountKey(this.session.account) === key;
		// without knowing what the server keeps nothing goes: protocol 1 would take note and task kinds off the cursor
		const abilities = await this.capabilities();
		if (!abilities) return { kind: 'failed', error: { kind: 'unreachable' } };
		const protocol = abilities.protocol;
		const notesToo = keepsNotes(abilities);
		const tasksToo = keepsTasks(abilities);
		const kinds = ['project', ...(notesToo ? ['note'] : []), ...(tasksToo ? ['task'] : [])];
		const pending = () => this.store.pending(notesToo, tasksToo);
		if ((await this.store.account()) === key) await this.store.startKinds(kinds, abilities.projectIcons, abilities.spaceLooks);
		let page: string | null = null;
		let roundSince = -1;
		let reset = false;
		// nothing to send: first only where this browser has reached
		if ((await this.store.account()) === key && (await this.store.initialized()) && !(await pending())) {
			const since = await this.store.cursor();
			const epoch = await this.store.epoch();
			const probe = await this.session.authorized((server, token) => this.api.sync(server, token, { since, epoch }));
			if (!probe.ok) {
				if (probe.error.kind === 'resetRequired') {
					reset = true;
					await this.store.reset();
				} else return { kind: 'failed', error: probe.error };
			} else {
				const delta = probe.value;
				if (delta.revision === since && !delta.more) return { kind: 'synced' };
				if (protocol >= 2) {
					if (!still()) return { kind: 'notSignedIn' };
					const empty: LocalSpaces = { account: key, spaces: [], deleted: [] };
					if (!(await this.store.apply(key, empty, [], delta, false))) return { kind: 'failed', error: { kind: 'unreachable' } };
					if (!delta.more && !(await pending())) return { kind: 'synced' };
					page = delta.page;
					roundSince = since;
				}
			}
		}
		await this.store.forAccount(key);
		await this.store.startKinds(kinds, abilities.projectIcons, abilities.spaceLooks);
		if (notesToo && abilities.blobs) await this.store.declarePictures();
		let local = await this.store.readSpaces();
		if (local.spaces.some((s) => s.remoteId == null)) {
			const listed = await this.session.authorized((server, token) => this.api.spaces(server, token));
			if (!listed.ok) return { kind: 'failed', error: listed.error };
			await this.store.assignSpaces(listed.value);
		}
		let initial = !(await this.store.initialized());
		const quietSince = () => new Date(this.now() - TEXT_QUIET_MS).toISOString();
		// a text changed here goes once what the account has new is here: one changed there too is joined to it first
		let asking = !initial;
		const writes = abilities.limits.writes;
		const budget = Math.floor((abilities.limits.bodyBytes * 3) / 4);
		let blockedAt = -1;
		// a round that keeps changing yields after a bounded number of pages: the next sync goes on
		for (let i = 0; i < 100; i++) {
			if (!still()) return { kind: 'notSignedIn' };
			const since = await this.store.cursor();
			// the cursor went back (something waited for a parent): the round starts again from there
			if (since !== roundSince) page = null;
			local = await this.store.readSpaces();
			const ids = new Map(local.spaces.map((s) => [s.id, s.remoteId]));
			const projects = initial ? [] : (await this.store.prepareProjects()).filter((p) => p.local == null || ids.get(p.local.space) != null).slice(0, writes);
			const rested = initial || !notesToo || projects.length >= writes ? [] : await this.store.prepareNotes(quietSince(), abilities.limits.noteBlobs);
			const allNotes = asking ? rested.filter((n) => !(n.withText && n.textBaseRevision > 0)) : rested;
			const notes = batch(allNotes, writes - projects.length, budget);
			const allTasks =
				initial || !tasksToo || notes.length < allNotes.length || projects.length + notes.length >= writes ? [] : await this.store.prepareTasks();
			const noteIds = new Set(notes.map((n) => n.id));
			const tasks = batchTasks(allTasks, noteIds, writes - projects.length - notes.length, budget - notes.reduce((s, n) => s + n.bytes, 0));
			// space removals wait until every project, note and task movement has been sent
			const drained = notes.length === rested.length && tasks.length === sendableTasks(allTasks, noteIds).length;
			const deletedSpaces = initial || !drained || projects.length + notes.length + tasks.length >= writes ? [] : local.deleted.filter((d) => d.pending);
			const request: SyncRequest = {
				since,
				page,
				epoch: await this.store.epoch(),
				projects: projects.flatMap((p) =>
					p.local
						? [
								{
									id: p.remoteId,
									spaceId: ids.get(p.local.space)!,
									name: p.local.name,
									updatedAt: p.updatedAt,
									baseRevision: p.baseRevision,
									icon: abilities.projectIcons ? iconToSend(p.local.icon) : undefined
								}
							]
						: []
				),
				deleted: projects.flatMap((p) => (p.deletedAt != null ? [{ id: p.remoteId, deletedAt: p.deletedAt, baseRevision: p.baseRevision }] : [])),
				notes: notes
					.filter((n) => n.deletedAt == null)
					.map((n) => ({
						id: n.id,
						spaceId: n.spaceId!,
						projectId: n.projectId,
						updatedAt: n.updatedAt,
						baseRevision: n.baseRevision,
						data: n.data!,
						text: n.withText ? { title: n.title, body: n.body, updatedAt: n.textUpdatedAt, baseRevision: n.textBaseRevision, blobs: n.blobs } : null
					})),
				deletedNotes: notes.flatMap((n) => (n.deletedAt != null ? [{ id: n.id, deletedAt: n.deletedAt, baseRevision: n.baseRevision }] : [])),
				tasks: tasks
					.filter((t) => t.deletedAt == null)
					.map((t) => ({
						id: t.id,
						spaceId: t.spaceId!,
						projectId: t.projectId,
						noteId: t.noteId,
						parentId: t.parentId,
						updatedAt: t.updatedAt,
						baseRevision: t.baseRevision,
						data: t.data!
					})),
				deletedTasks: tasks.flatMap((t) => (t.deletedAt != null ? [{ id: t.id, deletedAt: t.deletedAt, baseRevision: t.baseRevision }] : [])),
				// protocol 2 answers with every space whatever is sent: only what changed here goes
				spaces: protocol >= 2 ? local.spaces.filter((s) => s.pending) : local.spaces,
				deletedSpaces
			};
			const result = await this.session.authorized((server, token) => this.api.sync(server, token, request));
			if (!result.ok) {
				// another history of the account: once, from the start, nothing here touched
				if (result.error.kind === 'resetRequired' && !reset) {
					reset = true;
					await this.store.reset();
					initial = true;
					page = null;
					continue;
				}
				return { kind: 'failed', error: result.error };
			}
			if (!still()) return { kind: 'notSignedIn' };
			const delta = result.value;
			if (!(await this.store.apply(key, { ...local, deleted: deletedSpaces }, projects, delta, initial, notes, tasks))) {
				if ((await this.store.account()) !== key) return { kind: 'notSignedIn' };
				// something waits for what a later page brings: the round goes on from the cursor the store kept, once
				const at = await this.store.cursor();
				if (at === blockedAt) return { kind: 'failed', error: { kind: 'unreachable' } };
				blockedAt = at;
				page = null;
				roundSince = -1;
				continue;
			}
			page = delta.page;
			roundSince = since;
			if (!delta.more) {
				initial = false;
				asking = false;
				const notesLeft = notesToo && (await this.store.prepareNotes(quietSince(), abilities.limits.noteBlobs)).length > 0;
				// a task that waits for a note still resting isn't left to send now
				const tasksLeft = tasksToo && !notesLeft && sendableTasks(await this.store.prepareTasks(), new Set()).length > 0;
				const projectsLeft = (await this.store.prepareProjects()).some((p) => p.local == null || ids.get(p.local.space) != null);
				const spacesLeft = (await this.store.readSpaces()).deleted.some((d) => d.pending);
				if (!projectsLeft && !spacesLeft && !notesLeft && !tasksLeft) return { kind: 'synced' };
			}
		}
		return { kind: 'failed', error: { kind: 'unreachable' } };
	}
}
