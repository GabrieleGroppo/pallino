import type { Flow } from '$lib/data/Flow';
import type { PlaceId } from '$lib/data/ids';
import type { Place } from './Place';

/** The known locations, which "at …" recognises in a task. */
export interface PlaceRepository {
	observePlaces(): Flow<Place[]>;
	add(name: string): Promise<void>;
	remove(id: PlaceId): Promise<void>;
}
