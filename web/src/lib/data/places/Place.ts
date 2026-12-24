import type { PlaceId } from '$lib/data/ids';

/** A place the user goes often ("Home", "Main library"). Tasks name it with "at …". */
export interface Place {
	id: PlaceId;
	name: string;
}
