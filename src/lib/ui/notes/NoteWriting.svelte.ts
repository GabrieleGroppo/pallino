import type { AppContainer } from '$lib/app/AppContainer';
import { first } from '$lib/data/Flow';
import type { NoteId } from '$lib/data/ids';
import { removed, rewritten, type Embed } from '$lib/logic/notes/liveMarkdown';
import { imageLine } from '$lib/logic/notes/noteImages';
import { linesOf, withList, type NoteList, type NoteListItem } from '$lib/logic/notes/noteLists';
import { fillTemplateDates, noteDate, noteShortcuts, type ShortcutChoice, type TemplateChoice } from '$lib/logic/notes/templates';
import type { FormatCommand, FormatState } from './codemirror';
import type { LiveHandlers } from './live';
import type { SlashAction } from './slashMenu';
import type { NoteTaskActions } from './noteTasks.svelte';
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
	/** The space whose pictures the note shows, and whose name a template of another space is said with. */
	space: () => string | null;
	spaceName: (id: string) => string | undefined;
	/** Whether a picture that has finished saving still goes in the text (the editor may have closed meanwhile). */
	canInsert?: () => boolean;
	/** Whether the cursor was in the text: a list's panel puts it back there when it closes. */
	writingNow?: () => boolean;
	/** The tasks of the note's blocks: only a saved note has them. */
	tasks?: NoteTaskActions;
	toast: (message: string, undo?: () => void) => void;
}

/**
 * How a note is written, the same wherever its editor is: on its page and in Add. The "@" shortcuts (the dates and the
 * templates, ui/NoteShortcuts.kt), what the cursor is in for the bar (FormatBar), pictures chosen, pasted or dropped,
 * and the panels a table and a list open in (EmbedPanel, ListPanel, drawn by NoteWritingPanels). A page lays these out
 * as it wants; the mechanics are these alone.
 */
export class NoteWriting {
	/** What the cursor is in, for the bar. */
	formatting = $state.raw<FormatState>({ line: 'text', marks: [] });
	/** The choices after "@", where the cursor is. */
	shortcuts = $state.raw<{ from: number; to: number; choices: ShortcutChoice[] } | null>(null);
	/** Pictures being saved: the bar's picture button waits. */
	adding = $state(false);
	/** The table open in its editor. */
	panel = $state.raw<{ embed: Embed } | null>(null);
	/** The list open in its panel. */
	listPanel = $state.raw<NoteList | null>(null);
	readonly live: LiveHandlers;

	private templates: TemplateChoice[] = [];
	private listFromWriting = false;

	/** Called while a component starts: the pictures are its context. */
	constructor(private readonly o: NoteWritingOptions) {
		this.live = {
			open: (embed) => (this.panel = { embed }),
			list: (list) => {
				this.listFromWriting = o.writingNow?.() ?? true;
				this.listPanel = list;
			},
			tasks: o.tasks,
			pictures: providePictures(o.app, o.space)
		};
	}

	/** Keeps the templates "@" offers while the note is being written; the function returned stops. */
	watchTemplates(): () => void {
		return this.o.app.notes.observeNoteHeaders().subscribe((all) => {
			this.templates = all.filter((n) => n.type === 'template').map((n) => ({ id: n.id, title: n.title, space: n.space, hasText: n.preview.trim() !== '' }));
		});
	}

	/** The cursor moved: [before] is its line up to it (null with a selection), [head] where it is. */
	onCursor = (before: string | null, head: number) => {
		const found = before == null ? null : noteShortcuts(before, this.templates, this.o.spaceName);
		this.shortcuts = found ? { from: head - before!.length + found.start, to: head, choices: found.choices } : null;
	};

	/** A date or a template, for the "@" and what follows it. */
	pick = async (c: ShortcutChoice) => {
		const at = this.shortcuts;
		if (!at) return;
		const now = this.o.app.clock.now();
		let insert: string;
		if ('date' in c) insert = noteDate(c.date, now);
		else {
			const template = await first(this.o.app.notes.observeNote(c.template as NoteId));
			if (!template) return;
			// its "@date" and "@datetime" become today's
			insert = fillTemplateDates(template.body, now);
		}
		this.shortcuts = null;
		this.o.editor()?.replace(at.from, at.to, insert);
	};

	/** What "/" offers after the blocks: a picture (its [picker]), today's date, and the page's own [more]. */
	slash = (picker?: () => void, more: SlashAction[] = []): SlashAction[] => [
		...(picker ? [{ label: 'Picture', icon: 'image', names: 'image photo immagine foto', act: picker }] : []),
		{
			label: 'Date',
			icon: 'calendar',
			hint: '@date',
			names: 'today data oggi',
			insert: () => noteDate('date', this.o.app.clock.now())
		},
		...more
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
				else if (this.o.editor() === target && (this.o.canInsert?.() ?? true)) target.format({ insert: imageLine(picture.file) });
			}
		} finally {
			this.adding = false;
		}
		if (unread > 0) this.o.toast(unread === 1 ? 'Couldn’t add that picture' : `Couldn’t add ${unread} pictures`);
	};

	/** What the table's editor wrote, in the text: one step for Ctrl Z, the cursor in the text again. */
	fromPanel = (source: string | null, info = '') => {
		const p = this.panel;
		this.panel = null;
		const editor = this.o.editor();
		if (!p || !editor) return;
		const text = this.o.text();
		const next = source == null ? removed(p.embed, text) : rewritten(p.embed, text, source, info);
		if (next === text) return editor.focus();
		editor.edit(next);
		if (source == null) this.o.toast('Deleted', () => this.o.editor()?.edit(text));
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
