import type { Flow } from '$lib/data/Flow';
import type { SpaceId } from '$lib/data/ids';
import type { Person, Space } from './Space';

export type AddSpaceResult = { kind: 'added'; space: Space } | { kind: 'tooMany' };

/** The spaces and their people. */
export interface SpaceRepository {
	/** The spaces in their order; emits again after every change. */
	observeSpaces(): Flow<Space[]>;
	/** Adds a space at the end, unless there are already MAX_SPACES; a name in use gets a number. */
	add(name: string, palette: number): Promise<AddSpaceResult>;
	/** Saves a change; a name that is empty or another space's isn't taken (false). */
	update(space: Space): Promise<boolean>;
	move(from: number, to: number): Promise<void>;
	/** Removes a space into the trash, with what is in it; the last space can't go. */
	delete(id: SpaceId): Promise<number | null>;
	/** Adds a person to a space; false if the name is empty or someone there has it. */
	addPerson(space: SpaceId, person: Person): Promise<boolean>;
	/** Takes a person out of a space; their tasks stay, assigned to nobody. */
	removePerson(space: SpaceId, name: string): Promise<void>;
}
