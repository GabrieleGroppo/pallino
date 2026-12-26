import { failed, ok, type CloudResult } from '$lib/data/account/CloudAccount';
import { CloudHttp, list, num, optStr, str } from '$lib/data/account/remote/CloudHttp';
import type {
	Deletion,
	Json,
	NoteBlob,
	RemoteMember,
	RemoteNote,
	RemoteProject,
	RemoteSpace,
	RemoteSpaces,
	RemoteTask,
	SyncDelta,
	SyncOutcome,
	SyncRequest
} from '../SyncExchange';

/*
 * POST /v1/sync, GET /v1/spaces and GET /v1/capabilities of Pallino Cloud as they travel (the app's SyncDtos and
 * HttpSyncApi, SpaceDtos, HttpCapabilitiesApi). Only this file knows the JSON; the rest of the data layer sees the
 * models of SyncExchange.
 */

/** What the server says it can do (GET /v1/capabilities); protocol 1 when it says nothing of the sync. */
export interface ServerCapabilities {
	protocol: number;
	kinds: string[];
	sharing: boolean;
	versions: boolean;
	blobs: boolean;
	limits: { bodyBytes: number; writes: number; noteBlobs: number; noteTextBytes: number; noteTitleChars: number; blobBytes: number };
	/** API keys (capabilities.agent): how many an account may have and the actions of each kind; null without them. */
	agent: { keys: number; actions: Record<string, string[]> } | null;
	/** sync.project_icons: a project's icon travels with it, whatever the protocol. */
	projectIcons: boolean;
	/** sync.space_looks: each member of a space gives it the colour and shape they want, for themselves. */
	spaceLooks: boolean;
	/** password_reset: the server emails a link to who forgot their password. */
	passwordReset: boolean;
}

export const PROTOCOL_1: ServerCapabilities = {
	protocol: 1,
	kinds: ['project'],
	sharing: false,
	versions: false,
	blobs: false,
	limits: { bodyBytes: 4 << 20, writes: 200, noteBlobs: 100, noteTextBytes: 1 << 20, noteTitleChars: 500, blobBytes: 10 << 20 },
	agent: null,
	projectIcons: false,
	spaceLooks: false,
	passwordReset: false
};

function agentOf(o: unknown): ServerCapabilities['agent'] {
	const a = (o as Record<string, unknown>)?.agent as Record<string, unknown> | undefined;
	if (!a || typeof a !== 'object' || typeof a.keys !== 'number' || a.keys <= 0) return null;
	const actions = (a.actions ?? {}) as Record<string, unknown>;
	return {
		keys: a.keys,
		actions: Object.fromEntries(Object.entries(actions).map(([k, v]) => [k, Array.isArray(v) ? v.filter((x): x is string => typeof x === 'string') : []]))
	};
}

const SYNC_TIMEOUT = 60_000;

const resetRequired = (status: number, code: string) => (status === 409 && code === 'reset_required' ? ({ kind: 'resetRequired' } as const) : null);

function blobOf(o: unknown): NoteBlob {
	const r = o as Record<string, unknown>;
	const n = (v: unknown) => (typeof v === 'number' && v > 0 ? Math.floor(v) : 0);
	return { file: str(o, 'file'), width: n(r.w), height: n(r.h), bytes: n(r.bytes) };
}

const dataOf = (o: unknown): Json => {
	const d = (o as Record<string, unknown>)?.data;
	return d && typeof d === 'object' && !Array.isArray(d) ? (d as Json) : {};
};

function noteOf(o: unknown): RemoteNote {
	const t = (o as Record<string, unknown>).text;
	return {
		id: str(o, 'id'),
		spaceId: str(o, 'space_id'),
		projectId: optStr(o, 'project_id'),
		updatedAt: str(o, 'updated_at'),
		revision: num(o, 'revision'),
		data: dataOf(o),
		textRevision: typeof (o as Record<string, unknown>).text_revision === 'number' ? num(o, 'text_revision') : 0,
		text: t && typeof t === 'object' ? { title: str(t, 'title'), body: str(t, 'body'), updatedAt: str(t, 'updated_at'), blobs: list(t, 'blobs').map(blobOf) } : null
	};
}

function taskOf(o: unknown): RemoteTask {
	return {
		id: str(o, 'id'),
		spaceId: str(o, 'space_id'),
		projectId: optStr(o, 'project_id'),
		noteId: optStr(o, 'note_id'),
		parentId: optStr(o, 'parent_id'),
		updatedAt: str(o, 'updated_at'),
		revision: num(o, 'revision'),
		data: dataOf(o)
	};
}

function projectOf(o: unknown): RemoteProject {
	return {
		id: str(o, 'id'),
		spaceId: str(o, 'space_id'),
		name: str(o, 'name'),
		updatedAt: str(o, 'updated_at'),
		revision: num(o, 'revision'),
		icon: optStr(o, 'icon')
	};
}

function deletionOf(o: unknown): Deletion & { kind: string } {
	return {
		id: str(o, 'id'),
		kind: optStr(o, 'kind') ?? 'project',
		spaceId: optStr(o, 'space_id'),
		deletedAt: str(o, 'deleted_at'),
		revision: typeof (o as Record<string, unknown>).revision === 'number' ? num(o, 'revision') : 0
	};
}

function lookOf(o: unknown): RemoteSpace['look'] {
	const look = (o as Record<string, unknown>).look;
	if (look === undefined) return undefined;
	if (!look || typeof look !== 'object') return null;
	return { palette: num(look, 'palette'), updatedAt: str(look, 'updated_at') };
}

export function spaceOf(o: unknown): RemoteSpace {
	const r = o as Record<string, unknown>;
	const role = optStr(o, 'role');
	const members = Array.isArray(r.members)
		? (r.members as unknown[]).map((m): RemoteMember => ({ id: str(m, 'id'), name: optStr(m, 'name') ?? '', role: optStr(m, 'role') ?? 'member' }))
		: null;
	return {
		id: str(o, 'id'),
		name: str(o, 'name'),
		palette: typeof r.palette === 'number' ? r.palette : 0,
		prompt: optStr(o, 'prompt') ?? '',
		updatedAt: str(o, 'updated_at'),
		look: lookOf(o),
		owned: role == null || role === 'owner',
		sharing: members || role ? { membershipId: optStr(o, 'membership_id'), owner: optStr(o, 'owner'), members: members ?? [] } : null
	};
}

function spacesOf(o: unknown): RemoteSpaces {
	return {
		spaces: list(o, 'spaces').map(spaceOf),
		deleted: list(o, 'deleted').map((d) => ({ id: str(d, 'id'), deletedAt: str(d, 'deleted_at'), reason: optStr(d, 'reason') ?? 'deleted' })),
		rejected: list(o, 'rejected').filter((x): x is string => typeof x === 'string')
	};
}

function outcomeOf(o: unknown): SyncOutcome {
	const r = o as Record<string, unknown>;
	const kind = optStr(o, 'kind') ?? 'project';
	return {
		id: str(o, 'id'),
		kind,
		code: str(o, 'code'),
		reason: optStr(o, 'reason'),
		project: r.project ? projectOf(r.project) : null,
		note: r.note ? noteOf(r.note) : null,
		task: r.task ? taskOf(r.task) : null,
		deleted: r.deleted ? deletionOf(r.deleted) : null,
		missingBlobs: list(o, 'missing_blobs')
			.filter((x): x is string => typeof x === 'string')
			.map((x) => x.toLowerCase())
	};
}

export function deltaOf(o: unknown): SyncDelta {
	const deleted = list(o, 'deleted').map(deletionOf);
	const more = (o as Record<string, unknown>).more === true;
	const page = optStr(o, 'page');
	const revision = num(o, 'revision');
	const until = (o as Record<string, unknown>).until;
	return {
		revision,
		nextSince: num(o, 'next_since'),
		more,
		page: more && page ? page : null,
		epoch: optStr(o, 'epoch') || null,
		until: typeof until === 'number' ? until : revision,
		projects: list(o, 'projects').map(projectOf),
		deleted: deleted.filter((d) => d.kind === 'project'),
		notes: list(o, 'notes').map(noteOf),
		deletedNotes: deleted.filter((d) => d.kind === 'note'),
		tasks: list(o, 'tasks').map(taskOf),
		deletedTasks: deleted.filter((d) => d.kind === 'task'),
		outcomes: list(o, 'outcomes').map(outcomeOf),
		spaces: spacesOf((o as Record<string, unknown>).spaces)
	};
}

/** The request as it travels; lists only for the kinds that have something, so that an older server isn't asked more. */
export function requestBody(r: SyncRequest): Record<string, unknown> {
	const asks =
		!r.projects?.length &&
		!r.deleted?.length &&
		!r.spaces?.length &&
		!r.deletedSpaces?.length &&
		!r.notes?.length &&
		!r.deletedNotes?.length &&
		!r.tasks?.length &&
		!r.deletedTasks?.length;
	// nothing to send: only where this browser has reached, which the account reads without merging anything
	if (asks && !r.page) return r.epoch ? { since: r.since, epoch: r.epoch } : { since: r.since };
	const body: Record<string, unknown> = {
		since: r.since,
		// a server without sync.project_icons refuses the field, even null: it goes only when there is one
		projects: (r.projects ?? []).map((p) => ({
			id: p.id,
			space_id: p.spaceId,
			name: p.name,
			updated_at: p.updatedAt,
			base_revision: p.baseRevision,
			...(p.icon != null ? { icon: p.icon } : {})
		})),
		deleted: [
			...(r.deleted ?? []).map((d) => ({ id: d.id, deleted_at: d.deletedAt, base_revision: d.baseRevision })),
			...(r.deletedNotes ?? []).map((d) => ({ kind: 'note', id: d.id, deleted_at: d.deletedAt, base_revision: d.baseRevision })),
			...(r.deletedTasks ?? []).map((d) => ({ kind: 'task', id: d.id, deleted_at: d.deletedAt, base_revision: d.baseRevision }))
		],
		spaces: (r.spaces ?? [])
			.filter((s) => s.remoteId != null)
			.map((s) => ({
				id: s.remoteId,
				name: s.name,
				palette: s.palette,
				prompt: s.prompt,
				updated_at: s.updatedAt,
				// refused by a server without sync.space_looks: it goes only when there is one
				...(s.look ? { look: { palette: s.look.palette, updated_at: s.look.updatedAt } } : {})
			})),
		deleted_spaces: (r.deletedSpaces ?? []).map((d) => ({ id: d.remoteId, deleted_at: d.deletedAt }))
	};
	if (r.page) body.page = r.page;
	if (r.epoch) body.epoch = r.epoch;
	if (r.notes?.length) {
		body.notes = r.notes.map((n) => {
			const out: Record<string, unknown> = {
				id: n.id,
				space_id: n.spaceId,
				project_id: n.projectId,
				updated_at: n.updatedAt,
				base_revision: n.baseRevision,
				data: n.data
			};
			if (n.text) {
				out.text = {
					title: n.text.title,
					body: n.text.body,
					updated_at: n.text.updatedAt,
					base_revision: n.text.baseRevision,
					blobs: n.text.blobs.map((b) => ({ file: b.file, w: b.width, h: b.height, bytes: b.bytes }))
				};
			}
			return out;
		});
	}
	if (r.tasks?.length) {
		body.tasks = r.tasks.map((t) => ({
			id: t.id,
			space_id: t.spaceId,
			project_id: t.projectId,
			note_id: t.noteId,
			parent_id: t.parentId,
			updated_at: t.updatedAt,
			base_revision: t.baseRevision,
			data: t.data
		}));
	}
	return body;
}

export function capabilitiesOf(o: unknown): ServerCapabilities {
	const sync = (o as Record<string, unknown>)?.sync as Record<string, unknown> | undefined;
	const passwordReset = (o as Record<string, unknown>)?.password_reset === true;
	if (!sync || typeof sync !== 'object') return { ...PROTOCOL_1, agent: agentOf(o), passwordReset };
	const limits = (sync.limits ?? {}) as Record<string, unknown>;
	const n = (key: string, fallback: number) => (typeof limits[key] === 'number' && (limits[key] as number) > 0 ? (limits[key] as number) : fallback);
	return {
		protocol: typeof sync.protocol === 'number' ? sync.protocol : 1,
		kinds: Array.isArray(sync.kinds) ? sync.kinds.filter((k): k is string => typeof k === 'string') : ['project'],
		sharing: sync.sharing === true,
		versions: sync.versions === true,
		blobs: sync.blobs === true,
		limits: {
			bodyBytes: n('body_bytes', PROTOCOL_1.limits.bodyBytes),
			writes: n('writes', PROTOCOL_1.limits.writes),
			noteBlobs: n('note_blobs', PROTOCOL_1.limits.noteBlobs),
			noteTextBytes: n('note_text_bytes', PROTOCOL_1.limits.noteTextBytes),
			noteTitleChars: n('note_title_chars', PROTOCOL_1.limits.noteTitleChars),
			blobBytes: n('blob_bytes', PROTOCOL_1.limits.blobBytes)
		},
		agent: agentOf(o),
		projectIcons: sync.project_icons === true,
		spaceLooks: sync.space_looks === true,
		passwordReset
	};
}

export class SyncApi {
	constructor(private readonly http = new CloudHttp()) {}

	sync(server: string, token: string, request: SyncRequest): Promise<CloudResult<SyncDelta>> {
		return this.http.call(server, 'POST', '/v1/sync', { token, body: requestBody(request), timeoutMs: SYNC_TIMEOUT, errorFor: resetRequired, read: deltaOf });
	}

	spaces(server: string, token: string): Promise<CloudResult<RemoteSpace[]>> {
		return this.http.call(server, 'GET', '/v1/spaces', { token, read: (o) => (Array.isArray(o) ? o : list(o, 'spaces')).map(spaceOf) });
	}

	async capabilities(server: string): Promise<CloudResult<ServerCapabilities>> {
		const r = await this.http.call(server, 'GET', '/v1/capabilities', { read: capabilitiesOf });
		// a server from before capabilities: protocol 1
		if (!r.ok && r.error.kind === 'rejected' && r.error.status === 404) return ok(PROTOCOL_1);
		return r.ok ? r : failed(r.error);
	}
}
