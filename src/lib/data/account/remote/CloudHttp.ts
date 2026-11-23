import { failed, ok, type CloudError, type CloudResult } from '../CloudAccount';

/*
 * One exchange with Pallino Cloud's API v1 (the app's CloudHttp): JSON out, JSON back, a bearer token for what is the
 * user's. What the server refuses comes back as a CloudError; [errorFor] says what a status and the error's code mean
 * for this call (a 401 `invalid_credentials` is a wrong password, a 401 `unauthorized` an ended session).
 */

export interface CallOptions<T> {
	token?: string | null;
	body?: unknown;
	/** Default 15 s; the sync and the pictures take 60 s (the server's own limit). */
	timeoutMs?: number;
	errorFor?: (status: number, code: string) => CloudError | null;
	read?: (json: unknown) => T;
	/** Aborts the call from outside (a sign-out). */
	signal?: AbortSignal;
}

export type Fetch = typeof fetch;

export class CloudHttp {
	constructor(private readonly fetcher: Fetch = (...args) => fetch(...args)) {}

	async call<T = void>(server: string, method: string, path: string, options: CallOptions<T> = {}): Promise<CloudResult<T>> {
		const headers: Record<string, string> = { Accept: 'application/json' };
		if (options.body !== undefined) headers['Content-Type'] = 'application/json';
		if (options.token) headers.Authorization = `Bearer ${options.token}`;
		const timeout = new AbortController();
		const timer = setTimeout(() => timeout.abort(), options.timeoutMs ?? 15_000);
		const abort = () => timeout.abort();
		options.signal?.addEventListener('abort', abort);
		let response: Response;
		try {
			response = await this.fetcher(server.replace(/\/+$/, '') + path, {
				method,
				headers,
				body: options.body === undefined ? undefined : JSON.stringify(options.body),
				signal: timeout.signal,
				cache: 'no-store',
				credentials: 'omit'
			});
		} catch {
			clearTimeout(timer);
			options.signal?.removeEventListener('abort', abort);
			return failed({ kind: 'unreachable' });
		}
		try {
			const text = await response.text();
			if (response.ok) {
				if (!options.read) return ok(undefined as T);
				try {
					return ok(options.read(text === '' ? null : JSON.parse(text)));
				} catch {
					return failed({ kind: 'rejected', status: response.status, code: 'unreadable', message: "The server's answer couldn't be read." });
				}
			}
			let code = '';
			let message = '';
			try {
				const e = JSON.parse(text)?.error;
				code = typeof e?.code === 'string' ? e.code : '';
				message = typeof e?.message === 'string' ? e.message : '';
			} catch {
				// a proxy's page, not the API's error
			}
			const mapped = options.errorFor?.(response.status, code);
			if (mapped) return failed(mapped);
			if (response.status === 401) return failed({ kind: 'sessionEnded' });
			if (response.status === 429) return failed({ kind: 'tooManyAttempts' });
			// a gateway that can't reach the server is no answer from it
			if (response.status === 502 || response.status === 503 || response.status === 504) {
				if (code === '' || code === 'not_ready') return failed({ kind: 'unreachable' });
			}
			return failed({ kind: 'rejected', status: response.status, code, message: message || `The server answered ${response.status}.` });
		} catch {
			return failed({ kind: 'unreachable' });
		} finally {
			clearTimeout(timer);
			options.signal?.removeEventListener('abort', abort);
		}
	}
}

/** Field readers for the answers: a field that isn't what it says makes the answer unreadable. */
export function str(o: unknown, key: string): string {
	const v = (o as Record<string, unknown>)?.[key];
	if (typeof v !== 'string') throw new Error(`${key} is not a string`);
	return v;
}

export function optStr(o: unknown, key: string): string | null {
	const v = (o as Record<string, unknown>)?.[key];
	return typeof v === 'string' ? v : null;
}

export function num(o: unknown, key: string): number {
	const v = (o as Record<string, unknown>)?.[key];
	if (typeof v !== 'number' || !Number.isFinite(v)) throw new Error(`${key} is not a number`);
	return v;
}

export function list(o: unknown, key: string): unknown[] {
	const v = (o as Record<string, unknown>)?.[key];
	return Array.isArray(v) ? v : [];
}
