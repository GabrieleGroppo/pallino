import { StateFlow, type Flow } from '$lib/data/Flow';
import { SIGNED_OUT, failed, ok, type CloudAccount, type CloudProfile, type CloudResult, type SavedSession } from './CloudAccount';
import type { SignedIn } from './remote/CloudApi';
import type { SessionVault } from './SessionVault';

/*
 * The session with Pallino Cloud and its tokens (the app's VaultCloudSession): every call that is the user's goes
 * through [authorized]. An access token lasts 15 minutes; shortly before it ends, or when the server says it has, the
 * refresh token renews both (the server rotates them, and a spent refresh token used again ends the session). Renewals
 * happen one at a time across every tab of this browser (a Web Lock), and whoever waits for one uses the pair it
 * brought. The session ends only when the server refuses the refresh; no network is not an ended session, and nothing
 * here is touched when it ends.
 */

export interface Refresher {
	refresh(server: string, refreshToken: string): Promise<CloudResult<{ access: string; accessExpiresAt: string; refresh: string; refreshExpiresAt: string }>>;
}

/** A lock held across the tabs of this browser (navigator.locks), or within this page when there is none. */
export type Lock = <T>(name: string, fn: () => Promise<T>) => Promise<T>;

let chain: Promise<unknown> = Promise.resolve();
export const pageLock: Lock = (_name, fn) => {
	const run = chain.then(fn, fn);
	chain = run.catch(() => undefined);
	return run;
};

export const browserLock: Lock = (name, fn) =>
	typeof navigator !== 'undefined' && navigator.locks ? (navigator.locks.request(name, fn) as ReturnType<typeof fn>) : pageLock(name, fn);

/** Renewed a little before the end, so that a call doesn't start with a token about to be refused. */
const MARGIN_MS = 60_000;

const sameAccount = (a: CloudAccount, b: CloudAccount) => JSON.stringify(a) === JSON.stringify(b);

export class CloudSession {
	private readonly state: StateFlow<CloudAccount>;

	constructor(
		private readonly api: Refresher,
		private readonly vault: SessionVault,
		private readonly lock: Lock = browserLock,
		private readonly now: () => number = () => Date.now()
	) {
		this.state = new StateFlow(this.stateOf(vault.load()), sameAccount);
		// another tab signed in, renewed or signed out
		vault.onChange(() => (this.state.value = this.stateOf(vault.load())));
	}

	get account(): CloudAccount {
		return this.state.value;
	}

	observe(): Flow<CloudAccount> {
		return this.state;
	}

	start(server: string, signedIn: SignedIn) {
		this.remember({
			server,
			profile: signedIn.profile,
			access: signedIn.tokens.access,
			accessExpiresAt: signedIn.tokens.accessExpiresAt,
			refresh: signedIn.tokens.refresh,
			refreshExpiresAt: signedIn.tokens.refreshExpiresAt
		});
	}

	/** The profile as the server has it now. */
	profileSeen(profile: CloudProfile) {
		const saved = this.vault.load();
		if (saved) this.remember({ ...saved, profile });
	}

	forget() {
		this.vault.clear();
		this.state.value = SIGNED_OUT;
	}

	/** [call] with a valid access token: renewed first when it is about to end, and once more if the server refuses it. */
	async authorized<T>(call: (server: string, token: string) => Promise<CloudResult<T>>): Promise<CloudResult<T>> {
		const saved = this.vault.load();
		if (!saved) return failed({ kind: 'sessionEnded' });
		let fresh = saved;
		if (!this.usable(saved)) {
			const r = await this.renew(saved);
			if (!r.ok) return r;
			fresh = r.value;
		}
		const first = await call(fresh.server, fresh.access!);
		if (first.ok || first.error.kind !== 'sessionEnded') return first;
		const renewed = await this.renew(fresh);
		if (!renewed.ok) return renewed;
		const second = await call(renewed.value.server, renewed.value.access!);
		// a pair just renewed and refused: the session was ended on the server
		if (!second.ok && second.error.kind === 'sessionEnded') this.expire(renewed.value);
		return second;
	}

	/** The access token, when there is a session (renewed if needed): for a stream that can't be retried by itself. */
	async token(): Promise<CloudResult<{ server: string; token: string }>> {
		return this.authorized(async (server, token) => ok({ server, token }));
	}

	private usable(s: SavedSession) {
		return s.access != null && s.accessExpiresAt != null && Date.parse(s.accessExpiresAt) > this.now() + MARGIN_MS;
	}

	/** A renewed session, unless another call (in this tab or another) renewed it since [seen] was read. */
	private renew(seen: SavedSession): Promise<CloudResult<SavedSession>> {
		return this.lock('pallino-cloud-session', async () => {
			const saved = this.vault.load();
			if (!saved || saved.server !== seen.server || saved.profile.id !== seen.profile.id) return failed({ kind: 'sessionEnded' });
			if (saved.access !== seen.access && this.usable(saved)) {
				this.state.value = this.stateOf(saved);
				return ok(saved);
			}
			if (!saved.refresh || !saved.refreshExpiresAt || Date.parse(saved.refreshExpiresAt) <= this.now()) {
				this.expire(saved);
				return failed({ kind: 'sessionEnded' });
			}
			const r = await this.api.refresh(saved.server, saved.refresh);
			if (!r.ok) {
				if (r.error.kind === 'sessionEnded') this.expire(saved);
				return failed(r.error);
			}
			const renewed: SavedSession = {
				...saved,
				access: r.value.access,
				accessExpiresAt: r.value.accessExpiresAt,
				refresh: r.value.refresh,
				refreshExpiresAt: r.value.refreshExpiresAt
			};
			this.remember(renewed);
			return ok(renewed);
		});
	}

	private stateOf(saved: SavedSession | null): CloudAccount {
		if (!saved) return SIGNED_OUT;
		if (saved.refresh && saved.refreshExpiresAt && Date.parse(saved.refreshExpiresAt) > this.now()) return { kind: 'signedIn', server: saved.server, profile: saved.profile };
		return { kind: 'expired', server: saved.server, email: saved.profile.email };
	}

	private remember(session: SavedSession) {
		this.vault.save(session);
		this.state.value = this.stateOf(session);
	}

	/** The session has ended: who it was for stays, to sign in again. */
	private expire(saved: SavedSession) {
		this.remember({ ...saved, access: null, accessExpiresAt: null, refresh: null, refreshExpiresAt: null });
	}
}
