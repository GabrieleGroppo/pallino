import { beforeEach, describe, expect, it, vi } from 'vitest';
import { forgetLocks, isLocked, keepLock, LOCKS_KEY } from './noteLocks';

describe('the locked notes', () => {
	let kept: Map<string, string>;
	beforeEach(() => {
		kept = new Map();
		vi.stubGlobal('localStorage', {
			getItem: (k: string) => kept.get(k) ?? null,
			setItem: (k: string, v: string) => void kept.set(k, v),
			removeItem: (k: string) => void kept.delete(k)
		});
		return () => vi.unstubAllGlobals();
	});

	it('are the ones locked, until they are unlocked', () => {
		expect(isLocked('a')).toBe(false);
		keepLock('a', true);
		expect([isLocked('a'), isLocked('b')]).toEqual([true, false]);
		keepLock('a', false);
		expect(isLocked('a')).toBe(false);
	});

	it('are read as earlier versions kept them', () => {
		kept.set(LOCKS_KEY, JSON.stringify({ a: [1, 'm', 5], b: [0, 'l', 6] }));
		expect([isLocked('a'), isLocked('b')]).toEqual([true, false]);
	});

	it('are none when what is kept can’t be read', () => {
		for (const bad of ['{', '[]', 'null', '{"a":1}']) {
			kept.set(LOCKS_KEY, bad);
			expect(isLocked('a'), bad).toBe(false);
		}
	});

	it('go with their note, and with everything', () => {
		keepLock('a', true);
		keepLock('b', true);
		forgetLocks('a');
		expect([isLocked('a'), isLocked('b')]).toEqual([false, true]);
		forgetLocks();
		expect(kept.size).toBe(0);
	});

	it('are never more than three hundred: the oldest go', () => {
		const now = vi.spyOn(Date, 'now');
		for (let i = 0; i <= 300; i++) {
			now.mockReturnValue(i);
			keepLock(`n${i}`, true);
		}
		now.mockRestore();
		expect([isLocked('n0'), isLocked('n1'), isLocked('n300')]).toEqual([false, true, true]);
	});
});
