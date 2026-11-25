/*
 * Ids are opaque: a UUID for everything made here, whatever an import kept. Nobody parses them, orders by them or
 * does arithmetic on them; a list's order is its own (the position of a row). Branded strings stand for Kotlin's
 * value classes (TaskId, NoteId…): the compiler keeps one from being passed for another.
 */

declare const brand: unique symbol;
type Id<B extends string> = string & { readonly [brand]: B };

export type TaskId = Id<'TaskId'>;
export type NoteId = Id<'NoteId'>;
export type SpaceId = Id<'SpaceId'>;
export type ProjectId = Id<'ProjectId'>;
export type PlaceId = Id<'PlaceId'>;

function uuid(): string {
	if (typeof crypto !== 'undefined' && 'randomUUID' in crypto) return crypto.randomUUID();
	// crypto.randomUUID needs a secure context; a test or an insecure origin falls back to random bytes
	const b = new Uint8Array(16);
	(globalThis.crypto as Crypto).getRandomValues(b);
	b[6] = (b[6] & 0x0f) | 0x40;
	b[8] = (b[8] & 0x3f) | 0x80;
	const h = [...b].map((x) => x.toString(16).padStart(2, '0')).join('');
	return `${h.slice(0, 8)}-${h.slice(8, 12)}-${h.slice(12, 16)}-${h.slice(16, 20)}-${h.slice(20)}`;
}

export const newTaskId = () => uuid() as TaskId;
export const newNoteId = () => uuid() as NoteId;
export const newSpaceId = () => uuid() as SpaceId;
export const newProjectId = () => uuid() as ProjectId;
export const newPlaceId = () => uuid() as PlaceId;
export const newSavedFilterId = () => uuid();
