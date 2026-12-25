import { cachedPicture, forgetPicture, forgetPictures, keepPicture, sha256Hex } from '$lib/data/blobs/PictureCache';
import type { LocalStore } from '$lib/data/local/LocalStore';
import type { Statement } from '$lib/data/local/protocol';
import { imageHash, pictureExtension, pictureType } from '$lib/logic/notes/noteImages';
import { KEEP_DAYS, type AttachmentRepository, type Picture } from '../AttachmentRepository';
import { reduce } from '../ImageReduction';

const FILE = /^[0-9a-f]{64}\.(?:webp|png|jpe?g|gif)$/;

/** [AttachmentRepository] in this browser: the bytes in the Cache Storage (PictureCache), what they are in `attachments`. */
export class BrowserAttachmentRepository implements AttachmentRepository {
	constructor(
		private readonly store: LocalStore,
		private readonly now: () => Date = () => new Date()
	) {}

	private rows(hash: string, mime: string, width: number, height: number, bytes: number): Statement[] {
		return [
			{
				sql: 'INSERT OR IGNORE INTO attachments (hash, mime, width, height, bytes, created_at) VALUES (?, ?, ?, ?, ?, ?)',
				bind: [hash, mime, width, height, bytes, this.now().toISOString()]
			},
			// one the account was thought to give, or refused: here now, it goes (again)
			{ sql: "DELETE FROM blob_sync WHERE hash = ? AND state <> 'held'", bind: [hash] }
		];
	}

	async addImage(picture: Blob): Promise<Picture | null> {
		const r = await reduce(picture);
		if (!r) return null;
		const hash = await sha256Hex(await r.blob.arrayBuffer());
		const file = `${hash}.${r.extension}`;
		// the bytes first: a row says a picture is here
		if (!(await keepPicture(file, r.blob, r.type))) return null;
		await this.store.db.transaction(this.rows(hash, r.type, r.width, r.height, r.blob.size));
		return { file, width: r.width, height: r.height };
	}

	async addFile(file: string, bytes: Uint8Array): Promise<boolean> {
		if (!FILE.test(file)) return false;
		const copy = new Uint8Array(bytes);
		if ((await sha256Hex(copy.buffer)) !== imageHash(file)) return false;
		const type = pictureType(file);
		const blob = new Blob([copy], { type });
		let width = 0;
		let height = 0;
		try {
			const bitmap = await createImageBitmap(blob);
			({ width, height } = bitmap);
			bitmap.close();
		} catch {
			// not a picture, whatever its name says
			return false;
		}
		if (!(await keepPicture(file, blob, type))) return false;
		await this.store.db.transaction(this.rows(imageHash(file), type, width, height, blob.size));
		return true;
	}

	async bytes(file: string): Promise<Uint8Array | null> {
		const picture = await cachedPicture(file);
		return picture ? new Uint8Array(await picture.arrayBuffer()) : null;
	}

	async forgetUnused(): Promise<number> {
		const before = new Date(this.now().getTime() - KEEP_DAYS * 86_400_000).toISOString();
		const { rows } = await this.store.db.query(
			`SELECT a.hash, a.mime FROM attachments a WHERE a.created_at < ?
			 AND NOT EXISTS (SELECT 1 FROM note_attachments n WHERE n.hash = a.hash)
			 AND NOT EXISTS (SELECT 1 FROM trash t WHERE instr(t.data, a.hash) > 0)`,
			[before]
		);
		for (const [hash, mime] of rows) {
			await this.store.db.transaction([
				{ sql: 'DELETE FROM attachments WHERE hash = ? AND NOT EXISTS (SELECT 1 FROM note_attachments n WHERE n.hash = attachments.hash)', bind: [hash] }
			]);
			await forgetPicture(`${hash}.${pictureExtension(String(mime))}`);
		}
		return rows.length;
	}

	forgetAll(): Promise<void> {
		return forgetPictures();
	}
}
