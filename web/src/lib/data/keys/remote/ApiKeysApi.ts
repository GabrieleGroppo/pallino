import type { CloudResult } from '$lib/data/account/CloudAccount';
import { CloudHttp, str } from '$lib/data/account/remote/CloudHttp';

/*
 * The API key routes of Pallino Cloud's API v1 (/v1/keys, API.md «Chiavi API»; the app's HttpApiKeysApi and KeyDtos).
 * Spaces are their ids on the account, kinds and actions the server's names, times ISO-8601 text.
 */

/** What a key may do in one space of the account: for each kind ("project", "note", "task"), its actions. */
export interface KeyGrantDto {
	space_id: string;
	actions: Record<string, string[]>;
}

/** A key as the account lists it; [secret] only in the answer that makes it. */
export interface KeyDto {
	id: string;
	name: string;
	created_at: string;
	expires_at: string | null;
	last_used_at: string | null;
	expired: boolean;
	grants: KeyGrantDto[];
	secret: string | null;
}

function keyOf(o: unknown): KeyDto {
	const r = o as Record<string, unknown>;
	const grants = Array.isArray(r.grants) ? r.grants : [];
	return {
		id: str(o, 'id'),
		name: str(o, 'name'),
		created_at: str(o, 'created_at'),
		expires_at: typeof r.expires_at === 'string' ? r.expires_at : null,
		last_used_at: typeof r.last_used_at === 'string' ? r.last_used_at : null,
		expired: r.expired === true,
		grants: grants.map((g) => {
			const actions = ((g as Record<string, unknown>).actions ?? {}) as Record<string, unknown>;
			return {
				space_id: str(g, 'space_id'),
				actions: Object.fromEntries(Object.entries(actions).map(([k, v]) => [k, Array.isArray(v) ? v.filter((x): x is string => typeof x === 'string') : []]))
			};
		}),
		secret: typeof r.secret === 'string' ? r.secret : null
	};
}

/** A wrong password is the user's mistake, not an ended session (a 401 with invalid_credentials). */
const passwordRefused = (status: number, code: string) => (status === 401 && code === 'invalid_credentials' ? ({ kind: 'wrongCredentials' } as const) : null);

export class ApiKeysApi {
	constructor(private readonly http = new CloudHttp()) {}

	list(server: string, token: string): Promise<CloudResult<KeyDto[]>> {
		return this.http.call(server, 'GET', '/v1/keys', { token, read: (o) => (Array.isArray(o) ? o : []).map(keyOf) });
	}

	create(server: string, token: string, body: { name: string; password: string; expires_at: string | null; grants: KeyGrantDto[] }): Promise<CloudResult<KeyDto>> {
		return this.http.call(server, 'POST', '/v1/keys', { token, body, read: keyOf, errorFor: passwordRefused });
	}

	/** [body].name renames; [body].grants replaces them all, with the password. What isn't there isn't sent. */
	edit(server: string, token: string, id: string, body: { name?: string; password?: string; grants?: KeyGrantDto[] }): Promise<CloudResult<KeyDto>> {
		return this.http.call(server, 'PATCH', `/v1/keys/${id}`, { token, body, read: keyOf, errorFor: passwordRefused });
	}

	revoke(server: string, token: string, id: string): Promise<CloudResult<void>> {
		return this.http.call(server, 'DELETE', `/v1/keys/${id}`, { token });
	}
}
