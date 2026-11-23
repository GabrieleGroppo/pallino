import { failed, ok, type CloudResult } from '$lib/data/account/CloudAccount';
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
}
