import type { Flow } from '$lib/data/Flow';
import type { NoteId } from '$lib/data/ids';
import type { NewNote, Note } from './Note';

/** The notes, lists, bookmarks and templates of every space. */
export interface NoteRepository {
	/** Every note, in list order, archived ones and templates included; emits again after every change. */
	observeNotes(): Flow<Note[]>;
	/** When each note was last changed here (epoch ms): a web-only fact, for "Edited 2 min ago". */
	observeEdits(): Flow<Map<NoteId, number>>;
	/** Adds a note with a new id; its #tags become its tags and an &project its project. Returns it as saved. */
	add(note: NewNote): Promise<Note>;
	/** Saves a change to a note (its title, text, pin, project); a title taken from the text follows the text. */
	update(note: Note): Promise<void>;
	/** Settles a note after editing: the #tags written become its tags, an &project its project. */
	commit(id: NoteId): Promise<void>;
	archive(id: NoteId, archived: boolean): Promise<void>;
	/** Moves a note to the trash; its tasks stay, without the link. */
	delete(id: NoteId): Promise<number | null>;
	/** Ticks or unticks the to-do on [line]; in a list, a ticked item goes to the bottom. */
	toggleTodo(id: NoteId, line: number): Promise<void>;
}
