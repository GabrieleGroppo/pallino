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
	/**
	 * Gives a space another account shares with this one the colour and shape this account sees it with: nobody else's
	 * change. False when it isn't one, its server doesn't keep looks, or another space here has that one.
	 */
	setLook(id: SpaceId, palette: number): Promise<boolean>;
	move(from: number, to: number): Promise<void>;
	/**
	 * Removes a space into the trash; the last space can't go. With [moveTo] its tasks, notes and projects go to that
	 * space instead (a project whose name the other has joins it), as the phone's Move and delete; without, they go
	 * to the trash with it.
	 */
	delete(id: SpaceId, moveTo?: SpaceId | null): Promise<number | null>;
	/** What Move and delete does to the projects of [from], into [to]: each joins the one with its name, or moves. */
	movePlan(from: SpaceId, to: SpaceId): Promise<{ project: string; joins: string | null }[]>;
	/** Renames a person of a space, or gives them a role; their tasks follow the new name. False when it can't be. */
	updatePerson(space: SpaceId, name: string, person: Person): Promise<boolean>;
	/** Adds a person to a space; false if the name is empty or someone there has it. */
	addPerson(space: SpaceId, person: Person): Promise<boolean>;
	/** Takes a person out of a space; their tasks stay, assigned to nobody. */
	removePerson(space: SpaceId, name: string): Promise<void>;
}
