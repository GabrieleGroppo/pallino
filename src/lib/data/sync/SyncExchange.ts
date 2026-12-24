/*
 * One exchange of the content sync with the Pallino Cloud account, as the data layer sees it (the app's
 * data/sync/SyncExchange.kt): what goes (SyncRequest) and what comes back (SyncDelta), and the two sides of the
 * spaces (data/spaces/SpaceSyncState.kt). The engine, the store (data/sync/local) and the API (data/sync/remote) share
 * these; how they travel is the API's own. Times are ISO-8601 text, as the account sends and compares them.
 */

export type Json = Record<string, unknown>;

/** A project here, created or changed since the account last saw it; [baseRevision] is the one it was changed from. */
export interface ProjectWrite {
	id: string;
	spaceId: string;
	name: string;
	updatedAt: string;
	baseRevision: number;
	/** The icon's key, "" for none; only to a server with sync.project_icons, which rejects the field otherwise. */
	icon?: string;
}

export interface Removal {
	id: string;
	deletedAt: string;
	baseRevision: number;
}

/** A picture a note's text shows, as the text declares it: "<sha256>.<ext>", pixels and bytes (0: not known here). */
export interface NoteBlob {
	file: string;
	width: number;
	height: number;
	bytes: number;
}

export interface NoteText {
	title: string;
	body: string;
	updatedAt: string;
	baseRevision: number;
	blobs: NoteBlob[];
}

export interface NoteWrite {
	id: string;
	spaceId: string;
	projectId: string | null;
	updatedAt: string;
	baseRevision: number;
	data: Json;
	/** Only when the text changed here, or the account doesn't have the note. */
	text: NoteText | null;
}

export interface RemoteNoteText {
	title: string;
	body: string;
	updatedAt: string;
	blobs: NoteBlob[];
}

export interface RemoteNote {
	id: string;
	spaceId: string;
	projectId: string | null;
	updatedAt: string;
	revision: number;
	data: Json;
	textRevision: number;
	/** Only when newer than what was asked from, or in an outcome that needs it. */
	text: RemoteNoteText | null;
}

/** Something the account has as deleted; [spaceId] the space it was in (null for deletions from before protocol 2). */
export interface Deletion {
	id: string;
	spaceId: string | null;
	deletedAt: string;
	revision: number;
}

export interface TaskWrite {
	id: string;
	spaceId: string;
	projectId: string | null;
	noteId: string | null;
	parentId: string | null;
	updatedAt: string;
	baseRevision: number;
	data: Json;
}

export type RemoteTask = Omit<TaskWrite, 'baseRevision'> & { revision: number };

/** [icon] null leaves the choice here alone (a server or a project from before icons); "" takes it off. */
export interface RemoteProject {
	id: string;
	spaceId: string;
	name: string;
	updatedAt: string;
	revision: number;
	icon: string | null;
}

/** The colour and shape an account gave, for itself, to a space another one shares with it. */
export interface SpaceLook {
	palette: number;
	updatedAt: string;
}

/** A space here as the sync sends it. */
export interface LocalSpace {
	id: string;
	name: string;
	palette: number;
	prompt: string;
	remoteId: string | null;
	updatedAt: string;
	/** Nothing in it (tasks, notes, projects, people, a prompt), so nothing would mix were it to become another. */
	empty: boolean;
	/** Changed here since the account last had it (or never sent). */
	pending: boolean;
	/** The look chosen here for a space shared with this account, while the account hasn't got it. */
	look?: SpaceLook | null;
}

/** A space deleted here that the account had; [pending] until the account has heard of it. */
export interface LocalDeletion {
	id: string;
	remoteId: string;
	deletedAt: string;
	pending: boolean;
}

export interface LocalSpaces {
	account: string | null;
	spaces: LocalSpace[];
	deleted: LocalDeletion[];
}

export interface RemoteMember {
	id: string;
	name: string;
	role: string;
}

/** How the account shares a space: this account's membership, the owner's username, everyone in it. */
export interface RemoteSharing {
	membershipId: string | null;
	owner: string | null;
	members: RemoteMember[];
}

export interface RemoteSpace {
	id: string;
	name: string;
	/** As this account sees it: with its own [look], if it chose one. */
	palette: number;
	prompt: string;
	updatedAt: string;
	/** What this account chose for itself; null when it never did, undefined from a server without looks. */
	look?: SpaceLook | null;
	/** This account is its owner: one shared by another account is the owner's to rename. */
	owned: boolean;
	sharing: RemoteSharing | null;
}

/** A space gone for this account: `deleted` by its owner, or this account `removed` from it, or it `left`. */
export interface RemoteDeletion {
	id: string;
	deletedAt: string;
	reason: string;
}

export const lostAccess = (d: RemoteDeletion) => d.reason === 'removed' || d.reason === 'left';

export interface RemoteSpaces {
	spaces: RemoteSpace[];
	deleted: RemoteDeletion[];
	/** Ids sent that are another account's: the space here takes a new one. */
	rejected: string[];
}

export interface SyncRequest {
	since: number;
	page?: string | null;
	epoch?: string | null;
	projects?: ProjectWrite[];
	deleted?: Removal[];
	notes?: NoteWrite[];
	deletedNotes?: Removal[];
	tasks?: TaskWrite[];
	deletedTasks?: Removal[];
	spaces?: LocalSpace[];
	deletedSpaces?: LocalDeletion[];
}

/** What became of one write, with the record as it is on the account after. */
export interface SyncOutcome {
	id: string;
	kind: 'project' | 'note' | 'task' | string;
	code: string;
	reason: string | null;
	project: RemoteProject | null;
	note: RemoteNote | null;
	task: RemoteTask | null;
	deleted: Deletion | null;
	/** Of a note: the pictures its text declares that its space on the account hasn't (their hashes). */
	missingBlobs: string[];
}

export interface SyncDelta {
	/** The account's head. */
	revision: number;
	nextSince: number;
	more: boolean;
	/** Where the round goes on, with [more]. */
	page: string | null;
	epoch: string | null;
	/** The head the round was fixed at: a record past it may come before what it refers to. */
	until: number;
	projects: RemoteProject[];
	deleted: Deletion[];
	notes: RemoteNote[];
	deletedNotes: Deletion[];
	tasks: RemoteTask[];
	deletedTasks: Deletion[];
	outcomes: SyncOutcome[];
	spaces: RemoteSpaces;
}

/** A project change ready to go: [local] null when it was deleted here. */
export interface PendingProject {
	local: { id: string; space: string; name: string; icon: string } | null;
	localId: string;
	remoteId: string;
	updatedAt: string;
	deletedAt: string | null;
	baseRevision: number;
}

/**
 * A note change ready to go, its ids already the account's: written (header and text), or deleted ([deletedAt]).
 * The instants and bases are those of note_sync when it was read: they tell, when the answer comes, whether it changed
 * since.
 */
export interface PendingNote {
	id: string;
	spaceId: string | null;
	projectId: string | null;
	/** The data that goes, over what came last. */
	data: Json | null;
	title: string;
	body: string;
	updatedAt: string;
	textUpdatedAt: string;
	baseRevision: number;
	textBaseRevision: number;
	deletedAt: string | null;
	withText: boolean;
	blobs: NoteBlob[];
	/** About what it weighs in a request. */
	bytes: number;
}

/**
 * A task change ready to go. [waitsForNote] and [waitsForParent]: what it points to that the account hasn't got yet
 * but will; the task goes in the same request, or after.
 */
export interface PendingTask {
	id: string;
	spaceId: string | null;
	projectId: string | null;
	noteId: string | null;
	parentId: string | null;
	data: Json | null;
	updatedAt: string;
	baseRevision: number;
	deletedAt: string | null;
	waitsForNote: string | null;
	waitsForParent: string | null;
	bytes: number;
}

/** Those of [all] (parents first) that can go with the notes [notes]: what they point to is there, or goes first. */
export function sendableTasks(all: PendingTask[], notes: Set<string>): PendingTask[] {
	const going = new Set<string>();
	return all.filter((t) => {
		const ok = (t.waitsForNote == null || notes.has(t.waitsForNote)) && (t.waitsForParent == null || going.has(t.waitsForParent));
		if (ok) going.add(t.id);
		return ok;
	});
}

/** Something the account refused as it is, for Profile: what and why. */
export interface Refused {
	kind: 'project' | 'note' | 'task';
	id: string;
	name: string;
	reason: string;
}

/** An ISO-8601 instant in microseconds since the epoch, exactly (the account keeps microseconds); NaN when it isn't one. */
export function micros(iso: string): number {
	const m = /^(\d{4}-\d{2}-\d{2}T\d{2}:\d{2}:\d{2})(?:\.(\d{1,9}))?(Z|[+-]\d{2}:\d{2})$/.exec(iso);
	if (!m) return NaN;
	const seconds = Date.parse(`${m[1]}${m[3]}`);
	if (Number.isNaN(seconds)) return NaN;
	const fraction = (m[2] ?? '').padEnd(6, '0').slice(0, 6);
	return seconds * 1000 + Number(fraction);
}

/** Now as the sync writes it: ISO-8601 in UTC with milliseconds. */
export function nowIso(): string {
	return new Date().toISOString();
}

export const EPOCH_ISO = '1970-01-01T00:00:00Z';

export const CANONICAL_UUID = /^[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}$/;
