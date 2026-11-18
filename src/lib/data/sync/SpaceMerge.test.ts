import { describe, expect, it } from 'vitest';
import { mergePlan, remoteIdsFor, twinNames } from './SpaceMerge';
import type { LocalSpace, LocalSpaces, RemoteSpace } from './SyncExchange';

/* The rules that bring the spaces in step (the app's SpaceSyncTest and SpaceMergeTest, the cases that matter here). */

const U = (n: number) => `00000000-0000-4000-8000-${String(n).padStart(12, '0')}`;
const local = (id: string, name: string, more: Partial<LocalSpace> = {}): LocalSpace => ({
	id,
	name,
	palette: 1,
	prompt: '',
	remoteId: null,
	updatedAt: '1970-01-01T00:00:00Z',
	empty: false,
	pending: true,
	...more
});
const remote = (id: string, name: string, more: Partial<RemoteSpace> = {}): RemoteSpace => ({
	id,
	name,
	palette: 1,
	prompt: '',
	updatedAt: '2026-11-16T10:00:00.123456Z',
	owned: true,
	sharing: null,
	...more
});
const spaces = (s: LocalSpace[], deleted: LocalSpaces['deleted'] = []): LocalSpaces => ({ account: 'a', spaces: s, deleted });
let next = 100;
const newId = () => U(next++);

describe('remoteIdsFor', () => {
	it('the same id joins; an empty space takes the account’s by name; a UUID goes as it is; anything else gets one', () => {
		const ids = remoteIdsFor(
			spaces([local(U(1), 'Casa'), local('personal', 'Personal', { empty: true }), local(U(3), 'Uni'), local('old', 'Work')]),
			[remote(U(1), 'Casa'), remote(U(9), 'Personal')],
			() => U(50)
		);
		expect(ids.get(U(1))).toBe(U(1));
		expect(ids.get('personal')).toBe(U(9));
		expect(ids.get(U(3))).toBe(U(3));
		expect(ids.get('old')).toBe(U(50));
	});

	it('a space with something in it never joins one by its name', () => {
		const ids = remoteIdsFor(spaces([local(U(2), 'Personal')]), [remote(U(9), 'Personal')], newId);
		expect(ids.get(U(2))).toBe(U(2));
	});
});

describe('twinNames', () => {
	it('the lowest id keeps the name; a space shared by another account keeps it before any of this one', () => {
		const twins = twinNames([remote(U(2), 'Personal'), remote(U(1), 'Personal'), remote(U(3), 'Personal', { owned: false })]);
		expect(twins.get(U(3))).toBeUndefined();
		expect(twins.get(U(1))).toEqual({ name: 'Personal 2', twinOf: U(3) });
		expect(twins.get(U(2))).toEqual({ name: 'Personal 3', twinOf: U(3) });
	});
});

describe('mergePlan', () => {
	const sent = (s: LocalSpace[]) => spaces(s);

	it('the account’s answer to what was sent settles it, or takes the account’s name when it differs', () => {
		const here = local(U(1), 'Casa', { remoteId: U(1), updatedAt: '2026-11-16T09:00:00Z' });
		expect(mergePlan(spaces([here]), sent([here]), { spaces: [remote(U(1), 'Casa')], deleted: [], rejected: [] }, () => true, newId)).toEqual([
			{ kind: 'settle', id: U(1), updatedAt: '2026-11-16T10:00:00.123456Z' }
		]);
		expect(
			mergePlan(spaces([here]), sent([here]), { spaces: [remote(U(1), 'Home')], deleted: [], rejected: [] }, () => true, newId).map((s) => s.kind)
		).toEqual(['take']);
	});

	it('a change here after the account’s stays to send; one made while the answer travelled too', () => {
		const here = local(U(1), 'Renamed here', { remoteId: U(1), updatedAt: '2026-11-16T11:00:00Z' });
		const before = { ...here, updatedAt: '2026-11-16T08:00:00Z' };
		expect(mergePlan(spaces([here]), sent([before]), { spaces: [remote(U(1), 'Casa')], deleted: [], rejected: [] }, () => true, newId)).toEqual([]);
	});

	it('new on the account: it comes with its id', () => {
		const plan = mergePlan(spaces([]), sent([]), { spaces: [remote(U(7), 'Shared')], deleted: [], rejected: [] }, () => true, newId);
		expect(plan).toMatchObject([{ kind: 'take', id: U(7), name: 'Shared' }]);
	});

	it('out of a shared space: removed whatever changed here', () => {
		const here = local(U(1), 'Casa', { remoteId: U(1), updatedAt: '2099-01-01T00:00:00Z' });
		const plan = mergePlan(
			spaces([here]),
			sent([]),
			{ spaces: [], deleted: [{ id: U(1), deletedAt: '2026-11-16T10:00:00Z', reason: 'removed' }], rejected: [] },
			() => true,
			newId
		);
		expect(plan).toEqual([{ kind: 'remove', id: U(1), remoteId: U(1), deletedAt: '2026-11-16T10:00:00Z', lostAccess: true }]);
	});

	it('an id that is another account’s is forgotten first; a deletion the account had nothing for is done', () => {
		const here = local(U(1), 'Mine', { remoteId: U(1) });
		const plan = mergePlan(
			spaces([here], [{ id: U(5), remoteId: U(5), deletedAt: '2026-11-16T10:00:00Z', pending: true }]),
			spaces([], [{ id: U(5), remoteId: U(5), deletedAt: '2026-11-16T10:00:00Z', pending: true }]),
			{ spaces: [], deleted: [], rejected: [U(1)] },
			() => true,
			newId
		);
		expect(plan).toEqual([
			{ kind: 'forget', id: U(1) },
			{ kind: 'acknowledge', id: U(5) }
		]);
	});
});
