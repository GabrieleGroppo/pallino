import type { AppContainer } from '$lib/app/AppContainer';
import { first } from '$lib/data/Flow';
import type { NoteId, SpaceId, TaskId } from '$lib/data/ids';
import { MAX_PROJECTS, type Project } from '$lib/data/projects/Project';
import { ME, type Task } from '$lib/data/tasks/Task';
import { spaceCommandDone, type AddMode } from '$lib/logic/add/AddCommands';
import { offersAt, taken, type Offers } from '$lib/logic/add/offers';
import { dayOf, tasksSaid } from '$lib/logic/pool/labels';
import { personFor } from '$lib/logic/pool/people';
import { firstDay } from '$lib/logic/pool/order';
import type { PoolPlace, PoolTarget } from '$lib/logic/pool/Pool';
import { PoolLine } from '$lib/logic/pool/PoolLine';
import { projectSlug } from '$lib/logic/tasks/TaskLanguage';
import type { ShellViewModel } from '$lib/ui/shell/ShellViewModel.svelte';

/** Where this browser keeps what is written and not added yet. */
const KEPT = 'pallino.addDraft';

/** What is kept; earlier versions had more in it, left as it was. */
interface Draft {
	mode: AddMode;
	space: SpaceId | null;
	text: string;
	body: string;
}

type Toast = (message: string, undo?: () => void | Promise<void>) => void;

/** A task added, in its [project]; [noRoom]: the space can't have one more, so it is in none. */
interface Added {
	task: Task;
	project: Project | null;
	noRoom: boolean;
}

/** Of [made], the projects that weren't there [before]. */
function freshOf(made: Added[], before: Project[]): Project[] {
	const had = new Set(before.map((p) => p.id));
	return [...new Map(made.flatMap(({ project: p }) => (p && !had.has(p.id) ? [[p.id, p] as const] : []))).values()];
}

/** Keys typed this close together are one step of Undo. */
const PAUSE = 800;
const STEPS = 100;

/**
 * What is being added, whatever it is written on: Add's window, or a phone's sheet. The words are read, kept until they
 * are added, and saved here, so both make the same task of them.
 */
export class AddViewModel {
	open = $state(false);
	mode = $state<AddMode>('task');
	/** The task, as it is written. */
	text = $state('');
	/** The note. */
	body = $state('');
	/** The space chosen for it; null: its words and the page say. */
	picked = $state<SpaceId | null>(null);
	/** The project chosen for the note: null for none, undefined for the one of the page. */
	noteProject = $state<string | null | undefined>(undefined);
	/** Where the cursor is in the task; null when it isn't in it. */
	caret = $state<number | null>(null);
	/** The task just added, for the list to show where it went. */
	added = $state<TaskId | null>(null);
	/** What the list's filters let through, to say when a task just added isn't seen; null without filters. */
	filter: ((t: Task) => boolean) | null = null;

	writing = $derived((this.mode === 'task' ? this.text : this.body).trim() !== '');
	line = $derived.by(() => this.read(this.text));
	/** Where it goes. */
	target: PoolTarget | null = $derived.by(() => {
		if (this.mode === 'task') return this.targetOf(this.line, this.vm.place);
		const p = this.noteProject;
		return this.targetOf(this.read(p ? `#${p}` : ''), p === null ? { ...this.vm.place, tag: null } : this.vm.place);
	});
	/** There is something to add: "#thesis" alone, or a day, is of no task yet. */
	ready = $derived(this.target != null && (this.mode === 'task' ? this.line.title !== '' : this.writing));

	/** What the word being typed may be; hidden until another one, once it is sent away. */
	private hidden = $state<string | null>(null);
	private offered = $derived.by(() => (this.caret == null ? null : offersAt(this.line, this.caret, this.vm.pool, this.target?.space ?? null, this.app.clock.now())));
	private offeredFor = $derived(this.offered ? `${this.offered.start} ${this.text.slice(this.offered.start, this.offered.end)}` : null);
	offers: Offers | null = $derived(this.offeredFor === this.hidden ? null : this.offered);

	constructor(
		private readonly app: AppContainer,
		private readonly vm: ShellViewModel,
		private readonly toast: Toast
	) {
		try {
			const left = JSON.parse(localStorage.getItem(KEPT) ?? 'null') as Partial<Draft> | null;
			if (typeof left?.text === 'string') this.text = left.text.replace(/\s*\n\s*/g, ' ');
			if (typeof left?.body === 'string') this.body = left.body;
			if (left?.mode === 'note') this.mode = 'note';
			if (left?.space && (this.text.trim() || this.body.trim())) this.picked = left.space;
		} catch {
			// a private window, or nothing that can be read: it starts empty
		}
	}

	/** On its way to the database: until it is there, it is kept here. */
	saving = $state(false);
	/** The tasks added and not yet saved, as they were written: kept with the rest until they are. */
	private waiting: string[] = [];

	/** Writes down what is there, as it changes. */
	keep() {
		const { mode, picked: space, body } = this;
		const text = [...this.waiting, this.text].filter((t) => t.trim()).join('\n');
		if (this.saving && this.waiting.length === 0) return;
		try {
			if (text.trim() || body.trim()) localStorage.setItem(KEPT, JSON.stringify({ mode, space, text, body } satisfies Draft));
			else localStorage.removeItem(KEPT);
		} catch {
			// it lives as long as the page
		}
	}

	private read(text: string): PoolLine {
		return new PoolLine(text, this.app.clock.now(), this.vm.settings.dayParts);
	}

	private targetOf(line: PoolLine, place: PoolPlace, picked = this.picked): PoolTarget | null {
		return this.vm.pool.targetOf(line, place, picked, this.vm.settings.currentSpace);
	}

	/**
	 * Opens it for a task or a note, or as it was left. [words] are what a task starts from ("tomorrow", "#thesis"); in
	 * one already being written they take the place of what it says of the same.
	 */
	show(mode: AddMode = this.mode, words = '') {
		this.mode = mode;
		if (words !== '') this.put(`${this.text.trim() === '' ? words : this.saying(words)} `);
		this.caret = this.text.length;
		this.open = true;
	}

	private saying(words: string): string {
		const w = this.read(words);
		return this.line.put({
			edit: (l) => {
				if (w.hasDay) return l.withDay(words);
				if (w.hasPriority) return l.withPriority(w.task('' as SpaceId).prio);
				if (w.name != null) return l.inProject(w.name);
				return w.who != null ? l.withPerson(w.who) : l.text;
			}
		});
	}

	/** Its words go; the space chosen for them with them. */
	private empty() {
		if (this.mode === 'task') this.text = '';
		else this.body = '';
		this.past = this.future = [];
		this.picked = null;
		this.noteProject = undefined;
		this.caret = this.caret == null ? null : 0;
	}

	// ---- writing: each choice is a step of Undo of its own, typing a step a pause long ----
	private past = $state.raw<string[]>([]);
	private future = $state.raw<string[]>([]);
	private typedAt = 0;
	canUndo = $derived(this.past.length > 0);
	canRedo = $derived(this.future.length > 0);

	/** [text] as it was typed or pasted: on several lines it is a list of tasks, one to a line. */
	write(text: string) {
		const lines = text.split('\n').filter((l) => l.trim() !== '');
		if (lines.length > 1) {
			this.empty();
			void this.addAll(lines);
			return;
		}
		const next = text.includes('\n') ? (lines[0] ?? '') : text;
		if (next === this.text) return;
		const now = Date.now();
		if (now - this.typedAt > PAUSE || this.past.length === 0) this.past = [...this.past, this.text].slice(-STEPS);
		this.typedAt = now;
		this.future = [];
		this.text = next;
	}

	/** Writes [text], a choice's, with the [cursor] at its end unless told. */
	put(text: string, cursor = text.length) {
		if (text !== this.text) {
			this.past = [...this.past, this.text].slice(-STEPS);
			this.future = [];
			this.typedAt = 0;
			this.text = text;
		}
		this.caret = cursor;
	}

	undo() {
		const last = this.past.at(-1);
		if (last == null) return;
		this.future = [...this.future, this.text];
		this.past = this.past.slice(0, -1);
		this.text = last;
		this.caret = last.length;
	}

	redo() {
		const next = this.future.at(-1);
		if (next == null) return;
		this.past = [...this.past, this.text];
		this.future = this.future.slice(0, -1);
		this.text = next;
		this.caret = next.length;
	}

	/** Puts one of the [offers] in place of what is being typed; a space, chosen, goes from the words. */
	take(i: number) {
		const offer = this.offers?.items[i];
		if (!offer) return;
		const { text, cursor } = taken(this.text, this.offers!, offer);
		if (offer.insert == null) this.picked = offer.space;
		this.put(text, cursor);
	}

	hideOffers() {
		this.hidden = this.offeredFor;
	}

	/** "/uni" just finished with a space: it goes there, and the words lose it. */
	goSaid(): boolean {
		const done = this.caret == null ? null : spaceCommandDone(this.text, this.caret, this.vm.pool.spaces);
		if (!done) return false;
		this.picked = done.space.id;
		this.put(done.text, done.cursor);
		return true;
	}

	// ---- saving ----

	/** The tasks added go one after the other, in their order: two may name the same new project. */
	private last: Promise<unknown> = Promise.resolve();

	/** Adds the task written, and is ready for another. */
	async addTask() {
		const { line, target, text, picked } = this;
		if (line.title === '' || !target) return;
		// at once: a second Enter finds nothing to add, and the next task can be written and added while this one is saved
		this.waiting.push(text);
		this.saving = true;
		this.empty();
		const before = this.vm.pool.projects;
		const made = this.last.then(() => this.make(line, target));
		this.last = made.catch(() => undefined);
		const added = await made.catch(() => null);
		this.waiting.splice(this.waiting.indexOf(text), 1);
		if (this.waiting.length === 0) this.saving = false;
		this.keep();
		if (!added) {
			// back where it was written, unless another is being written by now
			if (this.text === '') {
				this.picked = picked;
				this.put(text);
			}
			return this.toast(`Couldn’t add “${line.title}”: try again`);
		}
		const { task, project, noRoom } = added;
		this.added = task.id;
		const day = firstDay(task);
		const said = [
			'Added',
			day == null ? '' : dayOf(day, this.vm.today),
			project ? `#${projectSlug(project.name)}` : '',
			this.vm.pool.spaces.length > 1 ? target.space.name : '',
			this.filter && !this.filter(task) ? 'Hidden by the filters' : ''
		];
		this.toast(noRoom ? `Added without its project: ${target.space.name} has ${MAX_PROJECTS} already` : said.filter(Boolean).join(' · '), () =>
			this.takeBack([added], before)
		);
	}

	private async projectOf({ space, name }: PoolTarget): Promise<Project | null> {
		return name == null ? null : this.app.projects.ensure(space.id, name);
	}

	private async make(line: PoolLine, target: PoolTarget): Promise<Added> {
		const project = await this.projectOf(target);
		const written = line.task(target.space.id);
		const who = personFor(target.space, this.vm.settings.firstName, written.who) || ME;
		const task = await this.app.tasks.add({ ...written, projectId: project?.id ?? null, who });
		return { task, project, noRoom: target.name != null && project == null };
	}

	private async addAll(texts: string[]) {
		const { pool, place } = this.vm;
		const added: Added[] = [];
		// each one goes over the one before: the last of the list first, so that they are in its order
		for (const text of [...texts].reverse()) {
			const line = this.read(text);
			const target = this.targetOf(line, place, null);
			if (line.title !== '' && target) added.unshift(await this.make(line, target));
		}
		if (added.length === 0) return;
		this.added = added[0].task.id;
		this.toast(added.length === 1 ? `Added “${added[0].task.title}”` : `${tasksSaid(added.length)} added`, () => this.takeBack(added, pool.projects));
	}

	/** What was just added goes, with the projects made for it when nothing else is in them. */
	private async takeBack(added: Added[], before: Project[]) {
		for (const a of added) await this.app.tasks.deleteTree(a.task.id);
		const fresh = freshOf(added, before);
		if (fresh.length === 0) return;
		const gone = new Set(added.map((a) => a.task.id));
		const notes = await first(this.app.notes.observeNoteHeaders());
		for (const p of fresh) {
			const used = this.vm.pool.tasks.some((t) => t.projectId === p.id && !gone.has(t.id)) || notes.some((n) => n.projectId === p.id);
			if (!used) await this.app.projects.delete(p.id);
		}
	}

	/** Makes a note of what is written of one, even of nothing; null when it couldn't be saved, and the words stay. */
	async addNote(): Promise<NoteId | null> {
		this.mode = 'note';
		const { target, body } = this;
		if (!target) return null;
		// at once, as for a task: a second time finds nothing to save
		const [picked, noteProject] = [this.picked, this.noteProject];
		this.saving = true;
		this.empty();
		try {
			const project = await this.projectOf(target);
			// a note is its text: its name is taken from it
			const note = await this.app.notes.add({ space: target.space.id, title: '', body, pinned: false, projectId: project?.id ?? null, type: 'note', archived: false });
			return note.id;
		} catch {
			[this.body, this.picked, this.noteProject] = [body, picked, noteProject];
			return null;
		} finally {
			this.saving = false;
		}
	}
}
