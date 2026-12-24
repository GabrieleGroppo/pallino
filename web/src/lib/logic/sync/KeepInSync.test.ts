import { describe, expect, it } from 'vitest';
import { SIGNED_OUT, type CloudAccount } from '$lib/data/account/CloudAccount';
import { StateFlow } from '$lib/data/Flow';
import type { SyncResult } from '$lib/data/sync/ContentSync';
import { KeepInSync } from './KeepInSync';

/* When the browser syncs (the app's KeepInSyncTest), with time that moves only when the test says. */

const SIGNED_IN: CloudAccount = { kind: 'signedIn', server: 's', profile: { id: 'u', username: 'u', email: 'u@x', firstName: 'U', lastName: 'X' } };

function harness(results: SyncResult[] = []) {
	const account = new StateFlow<CloudAccount>(SIGNED_OUT);
	let now = 0;
	const timers: { at: number; f: () => void; id: number }[] = [];
	let nextId = 1;
	let pending = false;
	let changed: ((t: Set<string>) => void) | null = null;
	let syncs = 0;
	const keeper = new KeepInSync({
		account,
		currentAccount: () => account.value,
		sync: async () => {
			syncs++;
			return results.shift() ?? { kind: 'synced' };
		},
		pending: async () => pending,
		cursor: async () => 0,
		listen: () => new Promise(() => {}),
		onLocalChange: (l) => ((changed = l), () => {}),
		onWake: () => () => {},
		timers: {
			set: (f, ms) => {
				const t = { at: now + ms, f, id: nextId++ };
				timers.push(t);
				return t.id;
			},
			clear: (id) => {
				const i = timers.findIndex((t) => t.id === id);
				if (i >= 0) timers.splice(i, 1);
			}
		}
	});
	const flush = () => new Promise((r) => setTimeout(r, 0));
	return {
		keeper,
		account,
		get syncs() {
			return syncs;
		},
		setPending: (v: boolean) => (pending = v),
		change: (...tables: string[]) => changed?.(new Set(tables)),
		async advance(ms: number) {
			now += ms;
			for (;;) {
				const due = timers.filter((t) => t.at <= now).sort((a, b) => a.at - b.at)[0];
				if (!due) break;
				timers.splice(timers.indexOf(due), 1);
				due.f();
				await flush();
				await flush();
			}
			await flush();
		},
		flush
	};
}

describe('KeepInSync', () => {
	it('signing in syncs; a change here goes two seconds later, once for a burst', async () => {
		const h = harness();
		h.keeper.start();
		h.account.value = SIGNED_IN;
		await h.flush();
		expect(h.syncs).toBe(1);
		h.setPending(true);
		h.change('tasks');
		await h.advance(1000);
		h.change('task_tags');
		await h.advance(1500);
		expect(h.syncs).toBe(1);
		await h.advance(600);
		expect(h.syncs).toBe(2);
	});

	it('what the sync itself wrote, with nothing waiting, asks nothing', async () => {
		const h = harness();
		h.keeper.start();
		h.account.value = SIGNED_IN;
		await h.flush();
		h.change('tasks');
		await h.advance(3000);
		expect(h.syncs).toBe(1);
	});

	it('no network: tried again later, longer each time; an ended session waits for a sign-in', async () => {
		const unreachable: SyncResult = { kind: 'failed', error: { kind: 'unreachable' } };
		const h = harness([unreachable, unreachable, { kind: 'failed', error: { kind: 'sessionEnded' } }]);
		h.keeper.start();
		h.account.value = SIGNED_IN;
		await h.flush();
		expect(h.keeper.status.value.phase).toBe('failed');
		await h.advance(KeepInSync.FIRST_RETRY_MS);
		expect(h.syncs).toBe(2);
		await h.advance(KeepInSync.FIRST_RETRY_MS);
		expect(h.syncs).toBe(2);
		await h.advance(KeepInSync.FIRST_RETRY_MS);
		expect(h.syncs).toBe(3);
		// nothing until the next periodic check
		await h.advance(KeepInSync.PERIOD_MS - 4 * KeepInSync.FIRST_RETRY_MS);
		expect(h.syncs).toBe(3);
	});

	it('signing out stops everything', async () => {
		const h = harness();
		h.keeper.start();
		h.account.value = SIGNED_IN;
		await h.flush();
		h.account.value = SIGNED_OUT;
		h.setPending(true);
		h.change('tasks');
		await h.advance(KeepInSync.PERIOD_MS * 2);
		expect(h.syncs).toBe(1);
		expect(h.keeper.status.value.phase).toBe('off');
	});
});
