import { describe, expect, it } from 'vitest';
import { failed, ok, type CloudResult } from '$lib/data/account/CloudAccount';
import { PROTOCOL_1 } from '$lib/data/sync/remote/SyncApi';
import { BlobTransfer, type BlobItem, type BlobTransferDeps, type BlobUpload } from './BlobTransfer';
import { BlobsApi } from './remote/BlobsApi';

/* What is sent of the pictures added here, and what becomes of each (the app's CloudBlobRepositoryTest). */

const H = (c: string) => c.repeat(64);
const item = (c: string, ext = 'webp'): BlobItem => ({ space: 's', remoteSpace: 'r', file: `${H(c)}.${ext}` });

function setup(items: BlobItem[], more: Partial<BlobTransferDeps> = {}, answer: (hash: string) => CloudResult<BlobUpload> = () => ok({ kind: 'stored' })) {
	const left = [...items];
	const said: string[] = [];
	const sent: string[] = [];
	const done = (what: string) => async (i: BlobItem, why?: string) => {
		said.push(`${what} ${i.file[0]}${why ? ` ${why}` : ''}`);
		left.splice(left.indexOf(i), 1);
	};
	const deps: BlobTransferDeps = {
		account: () => ({ kind: 'signedIn', server: 'http://cloud', profile: {} }) as never,
		authorized: (call) => call('http://cloud', 'token'),
		put: async (_s, _t, space, hash, type) => {
			sent.push(`${space} ${hash[0]} ${type}`);
			return answer(hash);
		},
		capabilities: async () => ({ ...PROTOCOL_1, blobs: true }),
		store: { uploads: async () => [...left], pictureHeld: done('held'), pictureRefused: done('refused'), pictureAway: done('away') },
		picture: async () => new Blob(['x']),
		...more
	};
	return { transfer: new BlobTransfer(deps), said, sent, left };
}

describe('the pictures added here', () => {
	it('go to their space, each with its type, and are held there', async () => {
		const t = setup([item('a'), item('b', 'jpg')]);
		expect(await t.transfer.transfer()).toBe('done');
		expect(t.sent).toEqual(['r a image/webp', 'r b image/jpeg']);
		expect(t.said).toEqual(['held a', 'held b']);
	});

	it('what the account won’t take isn’t sent again; a file gone from here is the account’s to give', async () => {
		const t = setup([item('a'), item('b'), item('c')], { picture: async (f) => (f[0] === 'b' ? null : new Blob(['x'.repeat(f[0] === 'c' ? 11 << 20 : 1)])) }, () => ok({ kind: 'refused', code: 'quota_exceeded' }));
		expect(await t.transfer.transfer()).toBe('done');
		expect(t.said).toEqual(['refused a quota_exceeded', 'away b', 'refused c blob_too_large']);
		expect(t.sent).toEqual(['r a image/webp']);
	});

	it('wait for the network, with nothing said of them; and for a server that keeps pictures', async () => {
		const off = setup([item('a')], {}, () => failed({ kind: 'unreachable' }));
		expect(await off.transfer.transfer()).toBe('retry');
		expect(off.said).toEqual([]);
		expect(await setup([item('a')], { capabilities: async () => null }).transfer.transfer()).toBe('retry');
		const none = setup([item('a')], { capabilities: async () => ({ ...PROTOCOL_1, blobs: false }) });
		expect(await none.transfer.transfer()).toBe('done');
		expect(none.sent).toEqual([]);
		const out = setup([item('a')], { account: () => ({ kind: 'signedOut' }) as never });
		expect(await out.transfer.transfer()).toBe('done');
		expect(out.sent).toEqual([]);
	});

	it('one added while others go isn’t left behind', async () => {
		const t = setup([item('a')]);
		const first = t.transfer.transfer();
		t.left.push(item('b'));
		const second = t.transfer.transfer();
		await Promise.all([first, second]);
		expect(t.said).toEqual(['held a', 'held b']);
	});
});

describe('the answers of the account', () => {
	const put = (status: number, body = '') => new BlobsApi(async () => new Response(status === 204 ? null : body, { status })).put('http://cloud/', 't', 's', H('a'), 'image/webp', new Blob(['x']));
	it('say stored, refused for good, or later', async () => {
		expect(await put(204)).toEqual(ok({ kind: 'stored' }));
		expect(await put(413, '{"error":{"code":"quota_exceeded","message":""}}')).toEqual(ok({ kind: 'refused', code: 'quota_exceeded' }));
		expect(await put(413, '<html>')).toEqual(ok({ kind: 'refused', code: 'http_413' }));
		expect(await put(400, '{"error":{"code":"hash_mismatch"}}')).toEqual(ok({ kind: 'refused', code: 'hash_mismatch' }));
		expect(await put(503)).toEqual(failed({ kind: 'unreachable' }));
		expect(await put(429)).toEqual(failed({ kind: 'tooManyAttempts' }));
		expect(await put(401)).toEqual(failed({ kind: 'sessionEnded' }));
	});
});
