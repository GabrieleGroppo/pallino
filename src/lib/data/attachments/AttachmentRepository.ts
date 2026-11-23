/** A picture of the notes: its file's name in img/ ("<hash>.webp") and its size, which keeps its room before it is read. */
export interface Picture {
	file: string;
	width: number;
	height: number;
}

/**
 * The pictures the notes show ("![words](img/<hash>.webp)"), as on the phone (data/attachments): files named by the
 * SHA-256 of their bytes, so the same picture in two notes is one file and a file never changes.
 */
export interface AttachmentRepository {
	/**
	 * A picture the user chose, made at most [MAX_SIDE] px on its long side, without what its camera wrote in it (place,
	 * time), and kept in this browser. Null when it can't be read, or can't be kept.
	 */
	addImage(picture: Blob): Promise<Picture | null>;
	/** Keeps [bytes] as the picture [file] ("<hash>.<ext>", from an imported zip). False when they aren't that hash. */
	addFile(file: string, bytes: Uint8Array): Promise<boolean>;
	/** The bytes of [file], for an export; null when this browser hasn't it. */
	bytes(file: string): Promise<Uint8Array | null>;
	/**
	 * Forgets the pictures added here that no note and no trash entry shows, [KEEP_DAYS] days after they came (a note put
	 * back from the trash finds its pictures; one just added and not yet saved isn't lost). How many went.
	 */
	forgetUnused(): Promise<number>;
	/** Erase: no picture stays in this browser. */
	forgetAll(): Promise<void>;
}

export const MAX_SIDE = 2048;
export const KEEP_DAYS = 3;
/** A picture bigger than this many pixels isn't read at all. */
export const MAX_PIXELS = 200_000_000;
