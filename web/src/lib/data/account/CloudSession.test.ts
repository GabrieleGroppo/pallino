import { describe, expect, it } from 'vitest';
import { failed, ok, type CloudResult, type SessionTokens } from './CloudAccount';
import { CloudSession, pageLock, type Refresher } from './CloudSession';
import { MemoryVault } from './SessionVault';

/* The session and its renewals (the app's VaultCloudSessionTest). */

const profile = { id: 'u1', username: 'ada', email: 'ada@example.com', firstName: 'Ada', lastName: 'L' };
const at = (ms: number) => new Date(ms).toISOString();

function session(refresh: (token: string) => Promise<CloudResult<SessionTokens>>, now = () => 1_000_000) {
	const vault = new MemoryVault();
	const api: Refresher = { refresh: (_s, t) => refresh(t) };
	const s = new CloudSession(api, vault, pageLock, now);
	s.start('http://cloud', {
		profile,
		tokens: { access: 'a0', accessExpiresAt: at(now() + 15 * 60_000), refresh: 'r0', refreshExpiresAt: at(now() + 90 * 86_400_000) }
	});
	return { s, vault };
}

describe('CloudSession', () => {
	it('a token about to end is renewed once, whoever asks at the same time', async () => {
		let calls = 0;
		let clock = 1_000_000;
		const { s } = session(
			async () => {
				calls++;
				await new Promise((r) => setTimeout(r, 10));
				return ok({ access: `a${calls}`, accessExpiresAt: at(clock + 15 * 60_000), refresh: `r${calls}`, refreshExpiresAt: at(clock + 86_400_000) });
			},
			() => clock
		);
		clock += 14.5 * 60_000;
		const used: string[] = [];
		await Promise.all([1, 2, 3].map(() => s.authorized(async (_sv, t) => (used.push(t), ok(t)))));
		expect(calls).toBe(1);
		expect(used).toEqual(['a1', 'a1', 'a1']);
	});

	it('a 401 renews and tries once more; a refused refresh ends the session, keeping who it was', async () => {
		let refreshOk = true;
		const { s } = session(async () => (refreshOk ? ok({ access: 'a1', accessExpiresAt: at(9e12), refresh: 'r1', refreshExpiresAt: at(9e12) }) : failed({ kind: 'sessionEnded' })));
		let n = 0;
		const r = await s.authorized(async (_sv, t) => (n++ === 0 ? failed({ kind: 'sessionEnded' }) : ok(t)));
		expect(r).toEqual(ok('a1'));
		refreshOk = false;
		const again = await s.authorized(async () => failed<string>({ kind: 'sessionEnded' }));
		expect(again).toEqual(failed({ kind: 'sessionEnded' }));
		expect(s.account).toEqual({ kind: 'expired', server: 'http://cloud', email: 'ada@example.com' });
	});

	it('no network is not an ended session', async () => {
		let clock = 1_000_000;
		const { s } = session(async () => failed({ kind: 'unreachable' }), () => clock);
		clock += 20 * 60_000;
		expect(await s.authorized(async () => ok(1))).toEqual(failed({ kind: 'unreachable' }));
		expect(s.account.kind).toBe('signedIn');
	});
});
