import type { AppContainer } from '$lib/app/AppContainer';
import { imageLine } from '$lib/logic/notes/noteImages';
import { linesOf, withList, type NoteList, type NoteListItem } from '$lib/logic/notes/noteLists';
import { dateShortcuts, noteDate, type DateShortcut } from '$lib/logic/notes/dateShortcuts';
import type { FormatCommand, FormatState } from './codemirror';
import type { LiveHandlers } from './live';
import type { SlashAction } from './slashMenu';
import type { NoteTaskActions } from './noteTasks';
import { providePictures } from './pictures';

/** What a page asks of its note editor (NoteEditor's own methods). */
export interface NoteEditorHandle {
	replace(from: number, to: number, insert: string): void;
	format(c: FormatCommand): void;
	edit(next: string, cursor?: number, focus?: boolean): void;
	current?(): { text: string; from: number; to: number } | null;
	focus(): void;
}

export interface NoteWritingOptions {
	app: AppContainer;
	editor: () => NoteEditorHandle | undefined;
	/** The text as it is now. */
	text: () => string;
	/** The space whose pictures the note shows. */
	space: () => string | null;
	/** Whether a picture that has finished saving still goes in the text (the editor may have closed meanwhile). */
	canInsert?: () => boolean;
	/** Whether the cursor was in the text: a list's panel puts it back there when it closes. */
	writingNow?: () => boolean;
	/** The tasks of the note's blocks: only a saved note has them. */
	tasks?: NoteTaskActions;
	toast: (message: string, undo?: () => void) => void;
}

/**
 * How a note is written, the same wherever its editor is: on its page and in Add. The dates after "@"
 * (ui/NoteShortcuts.kt), what the cursor is in for the bar (FormatBar), pictures chosen, pasted or dropped,
 * and the panel a list opens in (ListPanel, drawn by NoteWritingPanels). A page lays these out as it wants; the
 * mechanics are these alone.
 */
export class NoteWriting {
	/** What the cursor is in, for the bar. */
	formatting = $state.raw<FormatState>({ line: 'text', marks: [] });
	/** The dates after "@", where the cursor is. */
	shortcuts = $state.raw<{ from: number; to: number; choices: DateShortcut[] } | null>(null);
	/** Pictures being saved: the bar's picture button waits. */
	adding = $state(false);
	/** The list open in its panel. */
	listPanel = $state.raw<NoteList | null>(null);
	readonly live: LiveHandlers;

	private listFromWriting = false;

	/** Called while a component starts: the pictures are its context. */
	constructor(private readonly o: NoteWritingOptions) {
		this.live = {
			list: (list) => {
				this.listFromWriting = o.writingNow?.() ?? true;
				this.listPanel = list;
			},
			tasks: o.tasks,
			pictures: providePictures(o.app, o.space)
		};
	}

	/** The cursor moved: [before] is its line up to it (null with a selection), [head] where it is. */
	onCursor = (before: string | null, head: number) => {
		const found = before == null ? null : dateShortcuts(before);
		this.shortcuts = found ? { from: head - before!.length + found.start, to: head, choices: found.choices } : null;
	};

	/** The day, or the day and the time, for the "@" and what follows it. */
	pick = (c: DateShortcut) => {
		const at = this.shortcuts;
		if (!at) return;
		this.shortcuts = null;
		this.o.editor()?.replace(at.from, at.to, noteDate(c, this.o.app.clock.now()));
	};

	/** What "/" offers after the blocks: today's date, the page's [own], and a picture (its [picker]). */
	slash = (picker: () => void, own: SlashAction[] = []): SlashAction[] => [
		{ label: 'Date', icon: 'calendar', hint: '@date', names: 'today data oggi', insert: () => noteDate('date', this.o.app.clock.now()) },
		...own,
		{ label: 'Picture', icon: 'image', names: 'image photo immagine foto', act: picker }
	];

	/** Each picture on its own line where the cursor is (NotesScreen.kt, pickPicture). */
	addPictures = async (files: File[]) => {
		const target = this.o.editor();
		if (this.adding || !target) return;
		this.adding = true;
		let unread = 0;
		try {
			for (const f of files) {
				const picture = await this.o.app.attachments.addImage(f).catch(() => null);
				if (!picture) unread++;
				else if (this.o.editor() === target && (this.o.canInsert?.() ?? true)) target.format({ insert: imageLine(picture.file), picture: true });
			}
		} finally {
			this.adding = false;
		}
		if (unread > 0) this.o.toast(unread === 1 ? 'Couldn’t add that picture' : `Couldn’t add ${unread} pictures`);
	};

	/** What the list's panel made of its items, in the text: one step for Ctrl Z, the cursor by the words it was by. */
	fromListPanel = (items: NoteListItem[], doneLast: boolean) => {
		const list = this.listPanel;
		this.listPanel = null;
		const editor = this.o.editor();
		if (!list || !editor) return;
		const text = this.o.text();
		// the text changed under the panel: the list is not where it was
		const unchanged = text.length >= list.end && text.slice(list.start, list.end) === linesOf(list).join('\n');
		const next = unchanged ? withList(text, list, items, doneLast) : text;
		if (next !== text) editor.edit(next, undefined, this.listFromWriting);
		else if (this.listFromWriting) editor.focus();
	};
}
