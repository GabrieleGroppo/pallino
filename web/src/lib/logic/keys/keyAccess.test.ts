import { describe, expect, it } from 'vitest';
import type { ApiKey } from '$lib/data/keys/ApiKey';
import { reachOf, sameAccess, toggledAccess, toggledActions, usageOf } from './keyAccess';

/* KeyGrantsTest.kt and KeyTextTest.kt. */

describe('what a key may do', () => {
	it('brings read with any action but create, and read off leaves create alone', () => {
		expect(toggledActions([], 'complete')).toEqual(['read', 'complete']);
		expect(toggledActions([], 'create')).toEqual(['create']);
		expect(toggledActions(['read', 'create', 'edit', 'delete'], 'read')).toEqual(['create']);
		expect(toggledActions(['read', 'edit'], 'edit')).toEqual(['read']);
		expect(toggledActions(['read'], 'edit')).toEqual(['read', 'edit']);
	});

	it('drops a kind and a space left with nothing', () => {
		let a = toggledAccess({}, 's1', 'task', 'complete');
		expect(a).toEqual({ s1: { task: ['read', 'complete'] } });
		a = toggledAccess(a, 's1', 'note', 'read');
		a = toggledAccess(a, 's1', 'task', 'read');
		expect(a).toEqual({ s1: { note: ['read'] } });
		expect(toggledAccess(a, 's1', 'note', 'read')).toEqual({});
	});

	it('is the same whatever the order it was chosen in', () => {
		expect(sameAccess({ s1: { task: ['read', 'edit'], note: [] } }, { s1: { task: ['edit', 'read'] } })).toBe(true);
		expect(sameAccess({ s1: { task: ['read'] } }, { s2: { task: ['read'] } })).toBe(false);
	});
});

describe('a key as the list says it', () => {
	const key = (over: Partial<ApiKey>): ApiKey => ({
		id: 'k',
		name: 'Claude',
		createdAt: '2026-11-01T10:00:00Z',
		expiresAt: null,
		lastUsedAt: null,
		expired: false,
		access: {},
		otherSpaces: 0,
		...over
	});
	const spaces = [
		{ id: 's1', name: 'Casa' },
		{ id: 's2', name: 'Lavoro' }
	];

	it('says where it reaches and what', () => {
		expect(reachOf(key({ access: { s2: { task: ['read'] }, s1: { note: ['read'], task: ['read', 'complete'] } } }), spaces)).toBe('Casa: tasks, notes · Lavoro: tasks');
		expect(reachOf(key({ otherSpaces: 2 }), spaces)).toBe('2 spaces not on this computer');
		expect(reachOf(key({}), spaces)).toBe('No spaces');
	});

	it('says when it was used and until when it works', () => {
		const today = new Date(2026, 10, 23, 12);
		expect(usageOf(key({}), today)).toBe('Never used');
		expect(usageOf(key({ lastUsedAt: new Date(2026, 10, 23, 9).toISOString(), expiresAt: new Date(2026, 11, 18, 9).toISOString() }), today)).toBe(
			'Used today · Expires 18 Dec 2026'
		);
		expect(usageOf(key({ lastUsedAt: new Date(2026, 10, 22, 9).toISOString(), expired: true }), today)).toBe('Used yesterday · Expired');
	});
});
