import type { Flow } from '$lib/data/Flow';
import type { NoteId, SpaceId } from '$lib/data/ids';
import type { NoteContent } from '$lib/logic/notes/NoteFilters';
import type { NoteHit } from '$lib/logic/search/Search';
import type { NewNote, Note, NoteCount, NoteHeader } from './Note';

/**
 * The notes, lists, bookmarks and templates of every space. The lists get them without their text (headers); one
 * note's page gets it whole; what needs to read every text (the checklist filters, a search) is worked out where the
 * text is.
 */
export interface NoteRepository {
	/** Every note without its text, in list order, archived ones and templates included; emits again after every change. */
	observeNoteHeaders(): Flow<NoteHeader[]>;
	/** One note with its text, as it changes; null when there is none (deleted, or a wrong address). */
	observeNote(id: NoteId): Flow<Note | null>;
	/** How many notes, lists and bookmarks each space has in each project (or none), out of the archive. */
	observeNoteCounts(): Flow<NoteCount[]>;
	/** The notes whose to-dos match [content] (With unchecked items, …), as they change. */
	observeContentMatches(content: NoteContent): Flow<Set<NoteId>>;
	/** When each note was last changed here (epoch ms): a web-only fact, for "Edited 2 min ago". */
	observeEdits(): Flow<Map<NoteId, number>>;
	/**
	 * The notes (templates aside) of [space], or of all, with each of [words] (in lower case) in their title, text or
	 * #tags: the archived ones last, pinned ones first, then in list order; at most [limit].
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
	/** Pins or unpins a note. */
	setPinned(id: NoteId, pinned: boolean): Promise<void>;
	/**
	 * Saves a copy of note [id] as a template, with its space, project and tags; the note and its tasks stay as they are.
	 * null for a template or a note that isn't there.
	 */
	saveAsTemplate(id: NoteId): Promise<Note | null>;
	/**
	 * A new note from template [id], with its space, project and tags, its "@date" and "@datetime" written as the day
	 * it is made. null when [id] is no template.
	 */
	useTemplate(id: NoteId): Promise<Note | null>;
	/** Settles a note after editing: the #tags written become its tags, an &project its project. */
	commit(id: NoteId): Promise<void>;
	archive(id: NoteId, archived: boolean): Promise<void>;
	/** Moves a note to the trash; its tasks stay, without the link. */
	delete(id: NoteId): Promise<number | null>;
	/**
	 * Ticks or unticks the to-do on [line] of [note], as the page shows it (the line is its text's); in a list, a ticked
	 * item goes to the bottom. Written at once.
	 */
	toggleTodo(note: Note, line: number): Promise<void>;
}
