/*
 * GET /v1/events of Pallino Cloud (SSE), read with fetch: EventSource can't send the bearer token, and the API takes
 * none in the address. Each `changed` event carries the account's head; there is no history (no Last-Event-ID): on
 * every (re)connection the client syncs. The server writes a comment every 25 s; a minute without anything means the
 * connection is gone (the app's EventStream with its 60 s timeout).
 */

export type StreamEvent = { kind: 'revision'; revision: number } | { kind: 'open' } | { kind: 'closed' } | { kind: 'lost' };

const SILENCE_MS = 60_000;

/**
 * Listens until [signal] aborts or the stream ends; [onEvent] hears each event, then 'closed' (the server ended it: a
 * token's end) or 'lost' (no answer, a refusal, a minute of silence).
 */
export async function listen(server: string, token: string, onEvent: (e: StreamEvent) => void, signal: AbortSignal, fetcher: typeof fetch = fetch): Promise<void> {
	const local = new AbortController();
	const stop = () => local.abort();
	signal.addEventListener('abort', stop);
	let silence: ReturnType<typeof setTimeout> | null = null;
	let lost = false;
	const quiet = () => {
		if (silence) clearTimeout(silence);
		silence = setTimeout(() => {
			lost = true;
			local.abort();
		}, SILENCE_MS);
	};
	try {
		quiet();
		const response = await fetcher(server.replace(/\/+$/, '') + '/v1/events', {
			headers: { Authorization: `Bearer ${token}`, Accept: 'text/event-stream' },
			cache: 'no-store',
			credentials: 'omit',
			signal: local.signal
		});
		if (!response.ok || !response.body) {
			onEvent({ kind: 'lost' });
			return;
		}
		onEvent({ kind: 'open' });
		const reader = response.body.pipeThrough(new TextDecoderStream()).getReader();
		let buffer = '';
		let event = 'message';
		let data = '';
		for (;;) {
			const { value, done } = await reader.read();
			if (done) break;
			quiet();
			buffer += value;
			let end: number;
			while ((end = buffer.indexOf('\n')) >= 0) {
				const line = buffer.slice(0, end).replace(/\r$/, '');
				buffer = buffer.slice(end + 1);
				if (line === '') {
					if (event === 'changed' && data !== '') {
						try {
							const revision = JSON.parse(data)?.revision;
							if (typeof revision === 'number') onEvent({ kind: 'revision', revision });
						} catch {
							// an event that can't be read says only that something changed
							onEvent({ kind: 'revision', revision: Number.MAX_SAFE_INTEGER });
						}
					}
					event = 'message';
					data = '';
				} else if (line.startsWith(':')) {
					// heartbeat
				} else if (line.startsWith('event:')) event = line.slice(6).trim();
				else if (line.startsWith('data:')) data += (data ? '\n' : '') + line.slice(5).trimStart();
			}
		}
		onEvent({ kind: signal.aborted ? 'closed' : 'closed' });
	} catch {
		if (!signal.aborted) onEvent({ kind: lost ? 'lost' : 'lost' });
	} finally {
		if (silence) clearTimeout(silence);
		signal.removeEventListener('abort', stop);
	}
}
