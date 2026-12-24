import { failed, ok, type CloudResult } from '$lib/data/account/CloudAccount';
import type { BlobUpload } from '../BlobTransfer';
import type { Fetch } from '$lib/data/account/remote/CloudHttp';

/*
 * The pictures of notes on Pallino Cloud (pallino-cloud's API.md, «Immagini»; the app's HttpBlobApi): each belongs to
 * a space there, named by its SHA-256. Bytes, not JSON, so outside CloudHttp; its statuses mean the same.
 */
export class BlobsApi {
	constructor(private readonly fetcher: Fetch = (...args) => fetch(...args)) {}

	/** The picture [sha256] of [space]; null when the space hasn't it (not uploaded yet: asked again later). */
	async get(server: string, token: string, space: string, sha256: string): Promise<CloudResult<Blob | null>> {
		const timeout = new AbortController();
		const timer = setTimeout(() => timeout.abort(), 60_000);
		try {
			const response = await this.fetcher(`${server.replace(/\/+$/, '')}/v1/spaces/${space}/blobs/${sha256}`, {
				method: 'GET',
				headers: { Authorization: `Bearer ${token}`, Accept: 'image/*' },
				signal: timeout.signal,
				credentials: 'omit'
			});
			if (response.ok) return ok(await response.blob());
			if (response.status === 404) return ok(null);
			if (response.status === 401) return failed({ kind: 'sessionEnded' });
			if (response.status === 429) return failed({ kind: 'tooManyAttempts' });
			if (response.status === 502 || response.status === 504) return failed({ kind: 'unreachable' });
			return failed({ kind: 'rejected', status: response.status, code: response.status === 503 ? 'disabled' : '', message: `The server answered ${response.status}.` });
		} catch {
			return failed({ kind: 'unreachable' });
		} finally {
			clearTimeout(timer);
		}
	}

	/** Sends [picture] as [sha256] of [space] (204 also when it had it). What the account won't take is said by its code. */
	async put(server: string, token: string, space: string, sha256: string, type: string, picture: Blob): Promise<CloudResult<BlobUpload>> {
		const timeout = new AbortController();
		const timer = setTimeout(() => timeout.abort(), 120_000);
		try {
			const response = await this.fetcher(`${server.replace(/\/+$/, '')}/v1/spaces/${space}/blobs/${sha256}`, {
				method: 'PUT',
				headers: { Authorization: `Bearer ${token}`, 'Content-Type': type },
				body: picture,
				signal: timeout.signal,
				credentials: 'omit'
			});
			if (response.ok) return ok({ kind: 'stored' });
			if (response.status === 401) return failed({ kind: 'sessionEnded' });
			if (response.status === 429) return failed({ kind: 'tooManyAttempts' });
			let code = '';
			try {
				const e = JSON.parse(await response.text())?.error;
				code = typeof e?.code === 'string' ? e.code : '';
			} catch {
				// a proxy's page, not the API's error
			}
			// too large, no room left, not a picture, not its hash, not a space of the account any more: the same again later.
			// A proxy's own 413 says no code, and is as final
			if ([400, 404, 411, 413, 415].includes(response.status)) return ok({ kind: 'refused', code: code || `http_${response.status}` });
			return failed({ kind: 'unreachable' });
		} catch {
			return failed({ kind: 'unreachable' });
		} finally {
			clearTimeout(timer);
		}
	}
}
