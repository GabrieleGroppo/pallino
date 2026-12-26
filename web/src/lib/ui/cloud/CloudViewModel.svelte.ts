import type { AppContainer } from '$lib/app/AppContainer';
import { SIGNED_OUT, errorText, type CloudAccount, type CloudResult } from '$lib/data/account/CloudAccount';
import type { Registration } from '$lib/data/account/remote/CloudApi';
import type { SharedSpace, SyncState } from '$lib/data/sync/local/SqliteSyncStore';
import type { ServerCapabilities } from '$lib/data/sync/remote/SyncApi';
import { OFF, type SyncStatus } from '$lib/logic/sync/KeepInSync';

export interface CloudUiState {
	account: CloudAccount;
	status: SyncStatus;
	state: SyncState | null;
	sharing: SharedSpace[];
	capabilities: ServerCapabilities | null;
	/** Something is being asked of the server. */
	busy: boolean;
	/** What went wrong last, as a person reads it. */
	error: string | null;
}

/** Pallino Cloud in Profile (ui/account/AccountViewModel.kt): the account, how the sync goes, what it refused. */
export class CloudViewModel {
	uiState = $state.raw<CloudUiState>({ account: SIGNED_OUT, status: OFF, state: null, sharing: [], capabilities: null, busy: false, error: null });
	private readonly stops: (() => void)[] = [];

	constructor(private readonly app: AppContainer) {
		const cloud = app.cloud;
		const set = (patch: Partial<CloudUiState>) => (this.uiState = { ...this.uiState, ...patch });
		this.stops.push(
			cloud.observeAccount().subscribe((account) => {
				set({ account });
				if (account.kind === 'signedIn' && !this.uiState.capabilities) void cloud.capabilities().then((capabilities) => set({ capabilities }));
			}),
			cloud.observeStatus().subscribe((status) => set({ status })),
			cloud.observeState().subscribe((state) => set({ state })),
			cloud.observeSharing().subscribe((sharing) => set({ sharing }))
		);
		void cloud.capabilities().then((capabilities) => set({ capabilities }));
	}

	dispose() {
		this.stops.forEach((s) => s());
	}

	private async ask<T>(call: () => Promise<CloudResult<T>>): Promise<CloudResult<T>> {
		this.uiState = { ...this.uiState, busy: true, error: null };
		try {
			const r = await call();
			this.uiState = { ...this.uiState, busy: false, error: r.ok ? null : errorText(r.error) };
			return r;
		} catch (e) {
			this.uiState = { ...this.uiState, busy: false, error: String((e as Error)?.message ?? e) };
			return { ok: false, error: { kind: 'unreachable' } };
		}
	}

	clearError() {
		this.uiState = { ...this.uiState, error: null };
	}

	signIn(login: string, password: string) {
		return this.ask(() => this.app.cloud.signIn(login, password));
	}

	register(r: Registration) {
		if (r.password.length < 15) {
			this.uiState = { ...this.uiState, error: 'The password needs at least 15 characters: a few words make a good one.' };
			return Promise.resolve({ ok: false, error: { kind: 'rejected', status: 400, code: 'invalid_input', message: '' } } as CloudResult<void>);
		}
		return this.ask(() => this.app.cloud.register(r));
	}

	async signOut() {
		this.uiState = { ...this.uiState, busy: true };
		await this.app.cloud.signOut();
		this.uiState = { ...this.uiState, busy: false };
	}

	deleteAccount(password: string) {
		return this.ask(() => this.app.cloud.deleteAccount(password));
	}

	changePassword(current: string, next: string) {
		if (next.length < 15) {
			this.uiState = { ...this.uiState, error: 'The new password needs at least 15 characters.' };
			return Promise.resolve({ ok: false } as CloudResult<void>);
		}
		return this.ask(() => this.app.cloud.changePassword(current, next));
	}

	/** Asks for the link to a new password for [login]: the account there, if any, gets it by email. */
	async forgotPassword(login: string): Promise<boolean> {
		if (login.trim() === '') {
			this.uiState = { ...this.uiState, error: 'Write your username or email first.' };
			return false;
		}
		return (await this.ask(() => this.app.cloud.forgotPassword(login))).ok;
	}

	syncNow() {
		return this.app.cloud.syncNow();
	}
}
