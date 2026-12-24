import type { AppContainer } from '$lib/app/AppContainer';
import { first } from '$lib/data/Flow';
import type { SpaceId, TaskId } from '$lib/data/ids';
import { MAX_PROJECTS, type Project } from '$lib/data/projects/Project';
import { ME, type NewTask, type Task } from '$lib/data/tasks/Task';
import { dayOf, tasksSaid } from '$lib/logic/pool/labels';
import { personFor } from '$lib/logic/pool/people';
import { EVERYWHERE, firstDay, samePlace, type PoolPlace, type PoolTarget } from '$lib/logic/pool/Pool';
import { PoolLine } from '$lib/logic/pool/PoolLine';
import { typedSuggestions } from '$lib/logic/pool/suggestions';
import { projectSlug } from '$lib/logic/tasks/TaskLanguage';
import type { ShellViewModel } from '$lib/ui/shell/ShellViewModel.svelte';

/** Where this browser keeps what is on the line, and where earlier versions kept what was left on Add. */
const KEPT = 'pallino.line';
const KEPT_BEFORE = 'pallino.addDraft';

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

/**
 * The one line of Pallino: what is written on it is found and opened, or made a task on the surface that opens in its
 * place ([adding]) with the same words. It stays from Tasks to Notes, and until it is used: closing the page keeps it.
 */
export class LineViewModel {
	text = $state('');
	/** The new task's surface is open. */
	adding = $state(false);
	/** The space chosen for what is being written; null: its words say. */
	picked = $state<SpaceId | null>(null);
	/** What is shown, from the page's address. */
	place = $state.raw<PoolPlace>(EVERYWHERE);
	/** The task just added, for the list to show where it went. */
	added = $state<TaskId | null>(null);
	/** What the list's filters let through, to say when a task just added isn't seen; null without filters. */
	filter: ((t: Task) => boolean) | null = null;

	writing = $derived(this.text.trim() !== '');
	line = $derived.by(() => new PoolLine(this.text, this.app.clock.now(), this.vm.settings.dayParts));
	target: PoolTarget | null = $derived.by(() => this.vm.pool.targetOf(this.line, this.place, this.picked, this.vm.settings.currentSpace));
	/** The task the words are, to say what it will be; null when they say no title. */
	task: NewTask | null = $derived.by(() => {
		if (!this.target || this.line.title === '') return null;
		const t = this.line.task(this.target.space.id);
		return { ...t, who: personFor(this.target.space, this.vm.settings.firstName, t.who) };
	});
	/** The place the words are the name of: Enter opens it. */
	opens: PoolPlace | null = $derived.by(() => {
		const named = this.writing ? this.vm.pool.placeNamed(this.line) : null;
		return named && !samePlace(named, this.place) ? named : null;
	});
	finding = $derived.by(() => this.vm.pool.find(this.line, this.place));
	/** What the "#" or the "@" being typed may be. */
	typed = $derived.by(() => typedSuggestions(this.vm.pool, this.line, this.target?.space ?? null));

	constructor(
		private readonly app: AppContainer,
		private readonly vm: ShellViewModel,
		private readonly toast: Toast,
		private readonly go: (to: PoolPlace) => void
	) {
		try {
			this.text = localStorage.getItem(KEPT) ?? '';
		} catch {
			// a private window: it starts empty
		}
	}

	/** Writes down what is on the line, as it changes. */
	keep() {
		try {
			if (this.writing) localStorage.setItem(KEPT, this.text);
			else localStorage.removeItem(KEPT);
		} catch {
			// it lives as long as the page
		}
	}

	/** What was left on Add in earlier versions: a task goes on the line, a note among the others. */
	async takeLeft() {
		try {
			const left = JSON.parse(localStorage.getItem(KEPT_BEFORE) ?? 'null') as { text?: string; body?: string } | null;
			if (left == null) return;
			if (left.text?.trim() && !this.writing) this.text = left.text.replace(/\s*\n\s*/g, ' ');
			if (left.body?.trim()) {
				const target = this.vm.pool.targetOf(new PoolLine('', this.app.clock.now()), EVERYWHERE, null, this.vm.settings.currentSpace);
				if (!target) return;
				await this.app.notes.add({ space: target.space.id, title: '', body: left.body, pinned: false, projectId: null, type: 'note', archived: false });
				this.toast('The note you were writing is with the others');
			}
			localStorage.removeItem(KEPT_BEFORE);
		} catch {
			// nothing left, or nothing that can be read
		}
	}

	/** [text] as it was typed or pasted: on several lines it is a list of tasks, one to a line. */
	write(text: string) {
		if (!text.includes('\n')) {
			this.text = text;
			return;
		}
		const lines = text.split('\n').filter((l) => l.trim() !== '');
		if (lines.length > 1) {
			this.clear();
			void this.addAll(lines);
		} else this.text = lines[0] ?? '';
	}

	clear() {
		this.text = '';
		this.picked = null;
	}

	/** Opens the surface, with [words] in place of what is on the line when given. */
	open(words?: string) {
		if (words != null) this.text = words;
		this.adding = true;
	}

	/** Goes to the place the words are the name of; false when they aren't one. */
	openNamed(): boolean {
		const to = this.opens;
		if (!to) return false;
		this.adding = false;
		this.clear();
		this.go(to);
		return true;
	}

	/** On the surface: adds the task, or opens the place that is all its words say. */
	async enter() {
		if (!this.writing || this.openNamed()) return;
		const { line, target } = this;
		if (line.title === '' || !target) return;
		// at once: a second Enter finds nothing to add
		this.clear();
		const before = this.vm.pool.projects;
		const added = await this.add(line, target);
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

	private async add(line: PoolLine, target: PoolTarget): Promise<Added> {
		const project = target.name == null ? null : await this.app.projects.ensure(target.space.id, target.name);
		const written = line.task(target.space.id);
		const who = personFor(target.space, this.vm.settings.firstName, written.who) || ME;
		const task = await this.app.tasks.add({ ...written, projectId: project?.id ?? null, who });
		return { task, project, noRoom: target.name != null && project == null };
	}

	private async addAll(texts: string[]) {
		const { pool, settings } = this.vm;
		const added: Added[] = [];
		// each one goes over the one before: the last of the list first, so that they are in its order
		for (const text of [...texts].reverse()) {
			const line = new PoolLine(text, this.app.clock.now(), settings.dayParts);
			const target = pool.targetOf(line, this.place, null, settings.currentSpace);
			if (line.title !== '' && target) added.unshift(await this.add(line, target));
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
}
