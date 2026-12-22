import { getContext, setContext } from 'svelte';
import type { AppContainer } from '$lib/app/AppContainer';
import { first } from '$lib/data/Flow';
import { cachedPicture, keepPicture, sha256Hex } from '$lib/data/blobs/PictureCache';
import { imageHash, pictureType } from '$lib/logic/notes/noteImages';

/*
 * The pictures a note's page shows (ui/notes/NotePictures.kt): from this browser if it has them, else from Pallino
 * Cloud, in the note's space there, and kept. A picture whose bytes aren't the ones its name says is never shown nor
 * kept. One the account hasn't yet (on its way from the phone) is its room and its caption, asked again later.
 */

export type PictureState = { kind: 'here'; url: string } | { kind: 'waiting' } | { kind: 'none' };

export interface NotePictures {
	/** Picture [file] ("<sha256>.webp") of the note. */
	load(file: string): Promise<PictureState>;
	/** Its size in pixels, when the account or this browser said it. */
	size(file: string): Promise<{ width: number; height: number } | null>;
}

const KEY = Symbol('pallino-note-pictures');

/** The pictures of the note of [space] for what is drawn under this component. */
export function providePictures(app: AppContainer, space: () => string | null): NotePictures {
	return setContext<NotePictures>(KEY, {
		load: (file) => loadPicture(app, space(), file),
		async size(file) {
			const hash = imageHash(file);
			const { rows } = await app.db.query(
				'SELECT width, height FROM attachments WHERE hash = ? AND width > 0 UNION ALL SELECT width, height FROM blob_sync WHERE hash = ? AND width > 0 LIMIT 1',
				[hash, hash]
			);
			return rows.length > 0 ? { width: Number(rows[0][0]), height: Number(rows[0][1]) } : null;
		}
	});
}

export function notePictures(): NotePictures | null {
	return getContext<NotePictures | undefined>(KEY) ?? null;
}

/** What a picture drawn out of the page's components needs (one in the note's editor, live.ts): [pictures], as context. */
export function picturesContext(pictures: NotePictures): Map<symbol, NotePictures> {
	return new Map([[KEY, pictures]]);
}

/** Object URLs of the pictures shown in this page, and the loads on their way: one each, for the page's life. */
const urls = new Map<string, string>();
const loading = new Map<string, Promise<PictureState>>();

function loadPicture(app: AppContainer, space: string | null, file: string): Promise<PictureState> {
	const url = urls.get(file);
	if (url) return Promise.resolve({ kind: 'here', url });
	let p = loading.get(file);
	if (!p) {
		p = fetchPicture(app, space, file).finally(() => loading.delete(file));
		loading.set(file, p);
	}
	return p;
}

async function fetchPicture(app: AppContainer, space: string | null, file: string): Promise<PictureState> {
	const picture = await readPicture(app, space, file);
	return picture instanceof Blob ? shown(file, picture) : { kind: picture };
}

/** Picture [file] from this browser, or from the account's [space] and kept; 'waiting' when it can come later. */
async function readPicture(app: AppContainer, space: string | null, file: string): Promise<Blob | 'waiting' | 'none'> {
	const here = await cachedPicture(file);
	if (here) return here;
	const account = await first(app.cloud.observeAccount());
	if (account.kind !== 'signedIn' || !space) return 'none';
	const r = await app.cloud.picture(space, file);
	if (!r.ok) return r.error.kind === 'unreachable' || r.error.kind === 'tooManyAttempts' ? 'waiting' : 'none';
	if (!r.value) return 'waiting';
	const bytes = await r.value.arrayBuffer();
	if ((await sha256Hex(bytes)) !== imageHash(file)) return 'none';
	const type = pictureType(file);
	const picture = new Blob([bytes], { type });
	await keepPicture(file, picture, type);
	return picture;
}

/** The bytes of picture [file] of a note of [space], for an export; null when it can't be had. */
export async function pictureBytes(app: AppContainer, space: string | null, file: string): Promise<Uint8Array | null> {
	const picture = await readPicture(app, space, file);
	return picture instanceof Blob ? new Uint8Array(await picture.arrayBuffer()) : null;
}

function shown(file: string, picture: Blob): PictureState {
	const url = urls.get(file) ?? URL.createObjectURL(picture);
	urls.set(file, url);
	return { kind: 'here', url };
}

/** The address of picture [file] if this page has shown it: what printing a note puts in its page. */
export function shownPicture(file: string): string | null {
	return urls.get(file) ?? null;
}
