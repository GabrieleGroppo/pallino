import { newPlaceId, type PlaceId } from '$lib/data/ids';
import type { LocalStore } from '$lib/data/local/LocalStore';
import type { PlaceRepository } from '../PlaceRepository';

export class SqlitePlaceRepository implements PlaceRepository {
	constructor(private readonly store: LocalStore) {}

	observePlaces() {
		return this.store.places;
	}

	async add(name: string): Promise<void> {
		const n = name.trim();
		const places = await this.store.places.current();
		if (n === '' || places.some((p) => p.name.toLowerCase() === n.toLowerCase())) return;
		await this.store.write([
			{ sql: 'INSERT INTO places (id, position, name) VALUES (?, (SELECT COALESCE(MAX(position), -1) + 1 FROM places), ?)', bind: [newPlaceId(), n] }
		]);
	}

	async remove(id: PlaceId): Promise<void> {
		await this.store.write([{ sql: 'DELETE FROM places WHERE id = ?', bind: [id] }]);
	}
}
