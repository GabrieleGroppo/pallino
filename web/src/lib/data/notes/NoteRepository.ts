import type { Flow } from '$lib/data/Flow';
import type { NoteId, SpaceId } from '$lib/data/ids';
import type { Task } from '$lib/data/tasks/Task';
import type { NoteHit } from '$lib/logic/search/Search';
import type { NewNote, Note, NoteCount, NoteHeader } from './Note';

/**
 * The notes of every space. The lists get them without their text (headers); one
 * note's page gets it whole; what needs to read every text (the checklist filters, a search) is worked out where the
 * text is.
 */
export interface NoteRepository {
	/** Every note without its text, in list order; emits again after every change. */
	observeNoteHeaders(): Flow<NoteHeader[]>;
	/** One note with its text, as it changes; null when there is none (deleted, or a wrong address). */
	observeNote(id: NoteId): Flow<Note | null>;
	/** How many notes each space has in each project (or none), without the ones put away. */
	observeNoteCounts(): Flow<NoteCount[]>;
	/** When each note was last changed here (epoch ms): a web-only fact, for "Edited 2 min ago". */
	observeEdits(): Flow<Map<NoteId, number>>;
	/**
	 * The notes of [space], or of all, with each of [words] (in lower case) in their title, text or
	 * #tags: in list order, the ones put away last; at most [limit].
	 */
	search(words: string[], space: SpaceId | null, limit: number): Promise<NoteHit[]>;
	/** Adds a note with a new id; its #tags become its tags and an &project its project. Returns it as saved. */
	add(note: NewNote): Promise<Note>;
	/**
	 * Saves a change to a note (its title, text, project); a title taken from the text follows the text. [before]: the
	 * note as the caller has it, when it does (a page writing): the change is then written at once, without reading the
	 * note first. Returns the note as saved, null when there is none.
	 */
	update(note: Note, before?: Note): Promise<Note | null>;
	/**
	 * Moves a note to [space], out of its project, and the tasks linked to it with it (TaskRepository.moveWithNote).
	 * Returns those as they were, null when there is nothing to move.
	 */
	moveToSpace(id: NoteId, space: SpaceId): Promise<Task[] | null>;
	/** A note archived comes back among the others. */
	unarchive(id: NoteId): Promise<void>;
	/** Pins or unpins a note. */
	setPinned(id: NoteId, pinned: boolean): Promise<void>;
	/** Settles a note after editing: the #tags written become its tags, an &project its project. */
	commit(id: NoteId): Promise<void>;
	/** Moves a note to the trash; its tasks stay, without the link. */
	delete(id: NoteId): Promise<number | null>;
	/**
	 * Ticks or unticks the to-do on [line] of [note], as the page shows it (the line is its text's); in a list, a ticked
	 * item goes to the bottom. Written at once.
	 */
	toggleTodo(note: Note, line: number): Promise<void>;
}
