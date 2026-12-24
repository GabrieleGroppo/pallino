import { KEY_KINDS, type ApiKey, type KeyAccess, type KeyKind } from '$lib/data/keys/ApiKey';

/*
 * The rules of what a key may do (the app's logic/keys/KeyGrants.kt and ui/keys/KeyText.kt). Any action but read and
 * create needs read on the same kind, as the server wants: who changes or deletes a record sees it.
 */

/** [actions] with [action] turned on or off: read off leaves create alone; another one on brings read with it. */
export function toggledActions(actions: string[], action: string): string[] {
	const has = actions.includes(action);
	if (has && action === 'read') return actions.filter((a) => a === 'create');
	if (has) return actions.filter((a) => a !== action);
	if (action === 'read' || action === 'create') return [...actions, action];
	return actions.includes('read') ? [...actions, action] : [...actions, 'read', action];
}

/** [access] with [action] of [kind] in [space] turned on or off; a kind or a space left with nothing goes. */
export function toggledAccess(access: KeyAccess, space: string, kind: KeyKind, action: string): KeyAccess {
	const kinds = { ...(access[space] ?? {}) };
	const now = toggledActions(kinds[kind] ?? [], action);
	if (now.length > 0) kinds[kind] = now;
	else delete kinds[kind];
	const out = { ...access };
	if (Object.keys(kinds).length > 0) out[space] = kinds;
	else delete out[space];
	return out;
}

/** Whether two accesses let a key do the same, whatever the order they were chosen in. */
export function sameAccess(a: KeyAccess, b: KeyAccess): boolean {
	const norm = (x: KeyAccess) =>
		JSON.stringify(
			Object.keys(x)
				.sort()
				.map((s) => [s, KEY_KINDS.filter((k) => (x[s][k] ?? []).length > 0).map((k) => [k, [...(x[s][k] ?? [])].sort()])])
		);
	return norm(a) === norm(b);
}

const KIND_NAMES: Record<KeyKind, string> = { task: 'tasks', note: 'notes', project: 'projects' };

/** A kind's name, as a list heading: "Tasks". */
export function kindLabel(kind: KeyKind): string {
	return KIND_NAMES[kind][0].toUpperCase() + KIND_NAMES[kind].slice(1);
}

/** The server's name of an action, for a person; one not known yet as the server writes it. */
export function actionLabel(action: string): string {
	return action.length === 0 ? action : action[0].toUpperCase() + action.slice(1);
}

/** Where [key] reaches and what: "Casa: tasks, notes · Lavoro: tasks", the spaces in the order of [spaces]. */
export function reachOf(key: ApiKey, spaces: { id: string; name: string }[]): string {
	const here = spaces
		.filter((s) => key.access[s.id])
		.map((s) => `${s.name}: ${KEY_KINDS.filter((k) => (key.access[s.id][k] ?? []).length > 0).map((k) => KIND_NAMES[k]).join(', ')}`);
	const elsewhere = key.otherSpaces + Object.keys(key.access).filter((id) => !spaces.some((s) => s.id === id)).length;
	const others = elsewhere === 0 ? null : elsewhere === 1 ? '1 space not on this computer' : `${elsewhere} spaces not on this computer`;
	const all = others ? [...here, others] : here;
	return all.length > 0 ? all.join(' · ') : 'No spaces';
}

function dayOf(iso: string, today: Date): string {
	const d = new Date(iso);
	const same = (a: Date, b: Date) => a.getFullYear() === b.getFullYear() && a.getMonth() === b.getMonth() && a.getDate() === b.getDate();
	if (same(d, today)) return 'today';
	const yesterday = new Date(today);
	yesterday.setDate(today.getDate() - 1);
	if (same(d, yesterday)) return 'yesterday';
	return d.toLocaleDateString('en-GB', { day: 'numeric', month: 'short', year: 'numeric' });
}

/** When [key] was last used and until when it works: "Used today · Expires 18 Dec 2026". */
export function usageOf(key: ApiKey, today: Date): string {
	const used = key.lastUsedAt ? `Used ${dayOf(key.lastUsedAt, today)}` : 'Never used';
	const until = key.expired ? 'Expired' : key.expiresAt ? `Expires ${dayOf(key.expiresAt, today)}` : null;
	return until ? `${used} · ${until}` : used;
}
