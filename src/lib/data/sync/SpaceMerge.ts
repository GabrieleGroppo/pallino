import { freeSpaceName, sameSpaceName } from '$lib/data/spaces/Space';
import { CANONICAL_UUID, lostAccess, micros, type LocalSpaces, type RemoteSpace, type RemoteSpaces } from './SyncExchange';

/*
 * The rules that bring the spaces here and on the Pallino Cloud account in step (the app's data/spaces/SpaceMerge.kt).
 * The account decides each space by its latest change; here the browser chooses ids for what the account doesn't know
 * yet, and takes the account's answer. A space is its id, not its name: two spaces with the same name and different
 * ids stay two.
 */

const MAX_NAME_ON_ACCOUNT = 100;
const ROOM_FOR_A_NUMBER = 6;

/**
 * An id on the account for every space here that has none. The account's space with the same id is the same space
 * (a backup restored): they merge. A space goes with its own id when it can; one that isn't usable there gets a new one.
 * A name alone joins nothing, except that a space with nothing in it takes the account's with its name, so that every
 * new browser doesn't add an empty "Personal 2".
 */
export function remoteIdsFor(local: LocalSpaces, remote: RemoteSpace[], newId: () => string): Map<string, string> {
	const known = new Set([...local.spaces.flatMap((s) => (s.remoteId ? [s.remoteId] : [])), ...local.deleted.map((d) => d.remoteId)]);
	const onAccount = new Set(remote.map((r) => r.id));
	const unlinked = local.spaces.filter((s) => s.remoteId == null);
	const ids = new Map<string, string>();
	for (const s of unlinked) {
		if (onAccount.has(s.id) && !known.has(s.id)) {
			ids.set(s.id, s.id);
			known.add(s.id);
		}
	}
	for (const s of unlinked) {
		if (ids.has(s.id)) continue;
		const same = s.empty ? remote.find((r) => !known.has(r.id) && sameSpaceName(r.name, s.name))?.id : undefined;
		const own = CANONICAL_UUID.test(s.id) && !known.has(s.id) && !onAccount.has(s.id) ? s.id : undefined;
		const id = same ?? own ?? newId();
		ids.set(s.id, id);
		known.add(id);
	}
	return ids;
}

export interface TwinName {
	name: string;
	twinOf: string;
}

function withRoomForANumber(name: string): string {
	const most = MAX_NAME_ON_ACCOUNT - ROOM_FOR_A_NUMBER;
	const chars = [...name];
	return chars.length <= most ? name : chars.slice(0, most).join('').trimEnd();
}

/**
 * Of the spaces that share a name, the one with the lowest id keeps it and the others get a number; one another
 * account shares here keeps its name before any of this account's. It depends only on the account's answer, so two
 * clients looking at the same answer choose the same.
 */
export function twinNames(spaces: RemoteSpace[]): Map<string, TwinName> {
	const keepers: RemoteSpace[] = [];
	const twins: [RemoteSpace, RemoteSpace][] = [];
	const sorted = [...spaces].sort((a, b) => Number(a.owned) - Number(b.owned) || (a.id < b.id ? -1 : a.id > b.id ? 1 : 0));
	for (const s of sorted) {
		const keeper = keepers.find((k) => sameSpaceName(k.name, s.name));
		if (keeper) twins.push([s, keeper]);
		else keepers.push(s);
	}
	const taken = keepers.map((k) => k.name);
	const out = new Map<string, TwinName>();
	for (const [s, keeper] of twins) {
		const name = freeSpaceName(withRoomForANumber(s.name.trim()), taken);
		taken.push(name);
		out.set(s.id, { name, twinOf: keeper.id });
	}
	return out;
}

export type SpaceStep =
	/** Space [id] takes the account's [remote] (made when there is none), called [name] here. */
	| { kind: 'take'; id: string; remote: RemoteSpace; name: string; twinOf: string | null }
	/** Space [id] is as the account has it, since [updatedAt]. */
	| { kind: 'settle'; id: string; updatedAt: string }
	/** Deleted on the account; with [lostAccess] this account is out of it and it stays for the others. */
	| { kind: 'remove'; id: string; remoteId: string; deletedAt: string; lostAccess: boolean }
	/** The account knows that [id] was deleted here. */
	| { kind: 'acknowledge'; id: string }
	/** [id]'s id on the account can't be used: it needs a new one. */
	| { kind: 'forget'; id: string };

/**
 * What the account's state [remote], the answer to [sent], does to the spaces here as they are [now]. The account's
 * answer wins for what it got; what changed here while the answer travelled stays to send, unless the account's change
 * is later still. Forget steps come first, so that an id is free before another space here takes it.
 */
export function mergePlan(now: LocalSpaces, sent: LocalSpaces, remote: RemoteSpaces, isFree: (id: string) => boolean, newId: () => string): SpaceStep[] {
	const sentSpaces = new Map(sent.spaces.map((s) => [s.id, s]));
	const sentDeletions = new Map(sent.deleted.filter((d) => d.pending).map((d) => [d.id, d]));
	const byRemote = new Map(now.spaces.filter((s) => s.remoteId != null).map((s) => [s.remoteId!, s]));
	const deletedByRemote = new Map(now.deleted.map((d) => [d.remoteId, d]));
	const rejected = new Set(remote.rejected);
	const unchanged = (s: { id: string; updatedAt: string; remoteId: string | null }) => {
		const x = sentSpaces.get(s.id);
		return x != null && x.updatedAt === s.updatedAt && x.remoteId === s.remoteId;
	};
	const taken = new Set<string>();
	const freeId = (ids: string[]) => {
		const id = ids.find((i) => !taken.has(i) && isFree(i)) ?? newId();
		taken.add(id);
		return id;
	};
	const live = remote.spaces.filter((r) => !rejected.has(r.id));
	const twins = twinNames(live);
	const take = (id: string, r: RemoteSpace): SpaceStep => {
		const t = twins.get(r.id);
		return { kind: 'take', id, remote: r, name: t?.name ?? r.name, twinOf: t?.twinOf ?? null };
	};

	const forget: SpaceStep[] = [];
	const steps: SpaceStep[] = [];
	for (const id of remote.rejected) {
		const here = byRemote.get(id);
		if (here) forget.push({ kind: 'forget', id: here.id });
		const deleted = deletedByRemote.get(id);
		if (deleted) forget.push({ kind: 'forget', id: deleted.id });
	}
	for (const r of live) {
		const here = byRemote.get(r.id);
		const deleted = deletedByRemote.get(r.id);
		if (here) {
			// at the same instant the account's stands: that also sets right a name that found its place taken last time
			if (unchanged(here) || !(micros(r.updatedAt) < micros(here.updatedAt))) {
				steps.push(
					!twins.has(r.id) && here.name === r.name && here.palette === r.palette && here.prompt === r.prompt
						? { kind: 'settle', id: here.id, updatedAt: r.updatedAt }
						: take(here.id, r)
				);
			}
		} else if (deleted && deleted.pending && sentDeletions.get(deleted.id)?.deletedAt !== deleted.deletedAt) {
			// deleted here while the answer travelled: the deletion goes next time
		} else {
			// new on the account, or changed there after it was deleted here: it comes (back)
			const id = freeId(deleted ? [deleted.id, r.id] : [r.id]);
			if (deleted && id !== deleted.id) forget.push({ kind: 'forget', id: deleted.id });
			steps.push(take(id, r));
		}
	}
	const acknowledged = new Set<string>();
	for (const d of remote.deleted) {
		if (rejected.has(d.id)) continue;
		const here = byRemote.get(d.id);
		const deleted = deletedByRemote.get(d.id);
		// out of a space shared with this account: whatever changed here, it is no longer this account's
		if (here && (lostAccess(d) || unchanged(here) || !(micros(here.updatedAt) > micros(d.deletedAt)))) {
			steps.push({ kind: 'remove', id: here.id, remoteId: d.id, deletedAt: d.deletedAt, lostAccess: lostAccess(d) });
		} else if (deleted && deleted.pending) acknowledged.add(deleted.id);
	}
	// a deletion the account had nothing for (it never got the space): nothing more to say
	const onAccount = new Set([...remote.spaces.map((s) => s.id), ...remote.rejected]);
	for (const d of now.deleted) {
		if (d.pending && sentDeletions.get(d.id)?.deletedAt === d.deletedAt && !onAccount.has(d.remoteId)) acknowledged.add(d.id);
	}
	return [...forget, ...steps, ...[...acknowledged].map((id): SpaceStep => ({ kind: 'acknowledge', id }))];
}
