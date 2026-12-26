import type { ProjectId, SpaceId, TaskId } from '$lib/data/ids';
import type { Project } from '$lib/data/projects/Project';
import { personKey, type Space } from '$lib/data/spaces/Space';
import { ME, type Task } from '$lib/data/tasks/Task';
import { projectSlug } from '$lib/logic/tasks/TaskLanguage';
import { wordsOf } from './folded';
import { firstDay, inTime } from './order';
import { personFor } from './people';
import { tagKey, type PoolLine } from './PoolLine';

/* Port of logic/pool/Pool.kt, PoolPlace.kt, PoolTag.kt, PoolTarget.kt and PoolFinding.kt. */

/** What is shown: all of it, or a [space]; of either, only what is under a project ([tag], its key) when one is chosen. */
export interface PoolPlace {
	space: SpaceId | null;
	tag: string | null;
}

export const EVERYWHERE: PoolPlace = { space: null, tag: null };

export const samePlace = (a: PoolPlace, b: PoolPlace) => a.space === b.space && a.tag === b.tag;

/**
 * What a "#" calls up: the project of that name, one in each space that has it. A project stays a project, with its id;
 * this is only how it is named and looked at.
 */
export interface PoolTag {
	/** [tagKey] of its name. */
	key: string;
	name: string;
	/** What to write after "#" for it: "Charity dinner" → "Charity-dinner". */
	slug: string;
	projects: Project[];
	/** The spaces with a project of this name, in the spaces' order. */
	spaces: SpaceId[];
	/** The tasks still to do, by space. */
	open: Map<SpaceId, number>;
}

/** The tasks of [tag] still to do in [space], or everywhere. */
export function openIn(tag: PoolTag, space: SpaceId | null): number {
	if (space != null) return tag.open.get(space) ?? 0;
	let all = 0;
	for (const n of tag.open.values()) all += n;
	return all;
}

/** Where a line goes: a [space] and, in it, the project called [name] ([fresh]: not there yet), or none. */
export interface PoolTarget {
	space: Space;
	name: string | null;
	fresh: boolean;
}

/**
 * How what is found is like what is written: with all the words, here; none here but elsewhere; none with all the words,
 * the ones with most of them; or nothing.
 */
export type FindingKind = 'here' | 'elsewhere' | 'near' | 'nothing';

export interface PoolFinding {
	kind: FindingKind;
	/** What is still to do first. */
	tasks: Task[];
	/** The projects and the spaces whose name starts as the only word written: to open. */
	tags: PoolTag[];
	spaces: Space[];
	/** The words found, folded: the rows mark them. */
	words: string[];
}

const NOTHING: PoolFinding = { kind: 'nothing', tasks: [], tags: [], spaces: [], words: [] };

const MAX_PLACES = 3;
const MAX_NEAR = 12;
const FEW = 6;
/** One telling word that few tasks have, or two of any. */
const NEAR_ENOUGH = 4;

/** What a task says, to be looked for: worked out once, and kept as long as the task stays as it is. */
interface Words {
	title: string[];
	desc: string[];
}
const WORDS = new WeakMap<Task, Words>();

function wordsFor(t: Task): Words {
	let w = WORDS.get(t);
	if (!w) WORDS.set(t, (w = { title: wordsOf(t.title), desc: t.desc === '' ? [] : wordsOf(t.desc) }));
	return w;
}

const starts = (words: string[], as: string) => words.some((w) => w.startsWith(as));

/**
 * Everything the user has to do, as one pool: the spaces say with whom, "#" ([tags]) says about what. It is worked out
 * from the tasks and projects there are, and keeps nothing of its own.
 */
export class Pool {
	readonly spaces: Space[];
	readonly projects: Project[];
	private readonly firstName: string;
	private readonly projectById: Map<ProjectId, Project>;
	private readonly spaceById: Map<SpaceId, Space>;
	private readonly keyByProject: Map<ProjectId, string>;
	private tasksMade: Task[] | null;
	private byIdMade: Map<TaskId, Task> | null = null;
	private toDoMade: Task[] | null = null;
	private doneMade: Task[] | null = null;
	private tagsMade: PoolTag[] | null = null;
	private tagByKey = new Map<string, PoolTag>();
	/** The words of the names around a task: its space's, its project's, a person's. */
	private readonly nameWords = new Map<string, string[]>();

	/** [some]: only the tasks of a [whole] pool that pass ([only]). */
	constructor(
		spaces: Space[] = [],
		projects: Project[] = [],
		tasks: Task[] = [],
		firstName = '',
		private readonly some: { whole: Pool; passes: (t: Task) => boolean } | null = null
	) {
		const whole = some?.whole;
		this.spaces = spaces;
		this.projects = projects;
		this.tasksMade = whole ? null : tasks;
		this.firstName = firstName;
		this.projectById = whole?.projectById ?? new Map(projects.map((p) => [p.id, p]));
		this.keyByProject = whole?.keyByProject ?? new Map(projects.map((p) => [p.id, tagKey(p.name)]));
		this.spaceById = whole?.spaceById ?? new Map(spaces.map((s) => [s.id, s]));
	}

	/** The pool with only the tasks that pass: what it is asked for is all that is worked out. */
	only(passes: (t: Task) => boolean): Pool {
		return new Pool(this.spaces, this.projects, [], this.firstName, { whole: this, passes });
	}

	get tasks(): Task[] {
		return (this.tasksMade ??= this.some!.whole.tasks.filter(this.some!.passes));
	}

	private get byId(): Map<TaskId, Task> {
		if (!this.byIdMade) {
			this.byIdMade = new Map();
			for (const t of this.tasks) this.byIdMade.set(t.id, t);
		}
		return this.byIdMade;
	}

	/** What there is to do, by when it is: put in order once, however it is divided or narrowed after. */
	private get toDo(): Task[] {
		return (this.toDoMade ??= this.some ? this.some.whole.toDo.filter(this.some.passes) : inTime(this.tasks.filter((t) => !t.done)));
	}

	private get done(): Task[] {
		return (this.doneMade ??= this.some ? this.some.whole.done.filter(this.some.passes) : this.tasks.filter((t) => t.done));
	}

	space(id: SpaceId | null): Space | null {
		return (id && this.spaceById.get(id)) || null;
	}

	task(id: TaskId | null): Task | null {
		if (!this.some) return (id && this.byId.get(id)) || null;
		const t = this.some.whole.task(id);
		return t && this.some.passes(t) ? t : null;
	}

	project(id: ProjectId | null): Project | null {
		return (id && this.projectById.get(id)) || null;
	}

	/** Others see what is in it, so nothing goes there unless the user says so. */
	private shared(id: SpaceId): boolean {
		return (this.spaceById.get(id)?.people.length ?? 0) > 0;
	}

	/** What calls [task] up after "#": its project, by its key. */
	keyOf(task: Pick<Task, 'projectId'>): string | null {
		return (task.projectId && this.keyByProject.get(task.projectId)) || null;
	}

	/** The name [task] is shown under after "#": its project's. */
	nameOf(task: Pick<Task, 'projectId'>): string | null {
		return this.project(task.projectId)?.name ?? null;
	}

	/** What "#" can call up, the projects, those with most to do first: those of one name are one, whatever space they are in. */
	get tags(): PoolTag[] {
		if (this.tagsMade) return this.tagsMade;
		const made = new Map<string, PoolTag>();
		for (const p of this.projects) {
			const key = this.keyByProject.get(p.id)!;
			const tag = made.get(key);
			if (tag) tag.projects.push(p);
			else made.set(key, { key, name: p.name, slug: projectSlug(p.name), projects: [p], spaces: [], open: new Map() });
		}
		for (const tag of made.values()) {
			const homes = new Set(tag.projects.map((p) => p.space));
			tag.spaces = this.spaces.filter((s) => homes.has(s.id)).map((s) => s.id);
		}
		for (const t of this.tasks) {
			const key = t.done ? null : this.keyOf(t);
			if (key == null || !this.onItsOwn(t, (parent) => this.keyOf(parent) === key)) continue;
			const open = made.get(key)!.open;
			open.set(t.space, (open.get(t.space) ?? 0) + 1);
		}
		this.tagByKey = made;
		return (this.tagsMade = [...made.values()].sort((a, b) => openIn(b, null) - openIn(a, null)));
	}

	tag(key: string | null): PoolTag | null {
		if (key == null) return null;
		void this.tags;
		return this.tagByKey.get(key) ?? null;
	}

	/** The projects to choose from in [place], those with most to do there first; the one chosen is among them. */
	tagsIn(place: PoolPlace): PoolTag[] {
		return this.tags.filter((t) => place.space == null || t.spaces.includes(place.space)).sort((a, b) => openIn(b, place.space) - openIn(a, place.space));
	}

	/** [place] if it is still there, or as much of it as is: a space or a project deleted has nothing to show. */
	stillThere(place: PoolPlace): PoolPlace {
		const space = this.space(place.space)?.id ?? null;
		const tag = this.tag(place.tag);
		return { space, tag: tag && (space == null || tag.spaces.includes(space)) ? tag.key : null };
	}

	private has(place: PoolPlace, t: Task): boolean {
		return (place.space == null || t.space === place.space) && (place.tag == null || place.tag === this.keyOf(t));
	}

	/** The tasks of [place] as its list shows them: a subtask is with its task, unless it has a day of its own. */
	tasksIn(place: PoolPlace): Task[] {
		return this.listed(this.tasks, place);
	}

	/** Of them, what there is to do, by when it is. */
	toDoIn(place: PoolPlace): Task[] {
		return this.kept('to do', place, () => this.listed(this.toDo, place));
	}

	/** Of them, what is done. */
	doneIn(place: PoolPlace): Task[] {
		return this.kept('done', place, () => this.listed(this.done, place));
	}

	private readonly keptLists = new Map<string, Task[]>();

	/** A list asked for by more than one (the sidebar's numbers, the page's, its sections) is made once. */
	private kept(what: string, { space, tag }: PoolPlace, make: () => Task[]): Task[] {
		const key = JSON.stringify([what, space, tag]);
		let list = this.keptLists.get(key);
		if (!list) this.keptLists.set(key, (list = make()));
		return list;
	}

	private listed(tasks: Task[], place: PoolPlace): Task[] {
		return tasks.filter((t) => this.has(place, t) && this.onItsOwn(t, (parent) => this.has(place, parent)));
	}

	/** [t] has a row of its own where [shown] says which tasks are: its parent isn't there, or is on another day. */
	private onItsOwn(t: Task, shown: (t: Task) => boolean): boolean {
		const parent = this.task(t.parentId);
		if (!parent) return true;
		const day = firstDay(t);
		return !shown(parent) || (!t.done && day != null && day !== firstDay(parent));
	}

	/**
	 * Where [line] goes. The space the user [picked]; or the only one the person it is for is in; or the one shown, if the
	 * project is there or nowhere; or the project's own, a private one first. With nothing to say, [usual] or the first
	 * private one: never by chance where others would see it.
	 */
	targetOf(line: PoolLine, place: PoolPlace, picked: SpaceId | null = null, usual: SpaceId | null = null): PoolTarget | null {
		const tag = this.tag(line.name == null ? place.tag : tagKey(line.name));
		const homes = tag?.spaces ?? [];
		const id =
			picked ??
			(line.who ? this.onlySpaceOf(line.who) : null) ??
			(place.space && (homes.length === 0 || homes.includes(place.space)) ? place.space : null) ??
			homes.find((s) => !this.shared(s)) ??
			homes[0] ??
			(usual && this.spaceById.has(usual) && !this.shared(usual) ? usual : null) ??
			this.spaces.find((s) => !this.shared(s.id))?.id ??
			this.spaces[0]?.id;
		const space = this.space(id ?? null);
		if (!space) return null;
		return {
			space,
			name: tag?.projects.find((p) => p.space === space.id)?.name ?? tag?.name ?? line.name,
			fresh: line.name != null && tag == null
		};
	}

	/** The one space [who] (as written after "@") is in; null for the user, for someone new or in several. */
	private onlySpaceOf(who: string): SpaceId | null {
		const having = this.spaces.filter((s) => {
			const p = personFor(s, this.firstName, who);
			return p !== ME && s.people.some((x) => x.name === p);
		});
		return having.length === 1 ? having[0].id : null;
	}

	/** Reads the words of the tasks from [at] on for about [ms], so that looking for some doesn't wait for it; where it got to, or null when they are all read. */
	readWords(at: number, ms: number): number | null {
		const until = performance.now() + ms;
		for (let i = at; i < this.tasks.length; i++) {
			if (i % 50 === 0 && i > at && performance.now() > until) return i;
			wordsFor(this.tasks[i]);
		}
		return null;
	}

	private named(name: string | null | undefined, as: string): boolean {
		if (!name) return false;
		let words = this.nameWords.get(name);
		if (!words) this.nameWords.set(name, (words = wordsOf(name)));
		return starts(words, as);
	}

	/** Whether a word of [t], or of the names around it, starts as [as]. */
	private says(t: Task, as: string): boolean {
		const w = wordsFor(t);
		return starts(w.title, as) || starts(w.desc, as) || this.named(this.spaceById.get(t.space)?.name, as) || this.named(this.nameOf(t), as) || (t.who !== ME && this.named(t.who, as));
	}

	/** The tasks there are already like [line], first in [place], then anywhere, and the places called like it. */
	find(line: PoolLine, place: PoolPlace): PoolFinding {
		const asked = wordsOf(line.title);
		const name = line.name == null ? null : tagKey(line.name);
		const who = line.who == null ? null : personKey(line.who);
		const day = asked.length === 0 && name == null && who == null && line.hasDay ? line.task('' as SpaceId).day : null;
		if (asked.length === 0 && name == null && who == null && day == null) return NOTHING;
		const hit = (t: Task) =>
			(name == null || this.keyOf(t)?.startsWith(name) === true) &&
			(who == null || this.isFor(t, who)) &&
			(day == null || (!t.done && firstDay(t) === day)) &&
			(asked.length === 0 || asked.every((a) => this.says(t, a)));
		const all = this.tasks.filter(hit);
		const here = place.space == null && place.tag == null ? all : all.filter((t) => this.has(place, t));
		const near = all.length === 0 && asked.length > 1 ? this.near(asked, name) : [];
		const kind: FindingKind = here.length ? 'here' : all.length ? 'elsewhere' : near.length ? 'near' : 'nothing';
		const missing = (t: Task) => asked.filter((a) => !starts(wordsFor(t).title, a)).length;
		const found = here.length ? here : all.length ? all : near;
		const ranked = found.map((t) => ({ t, missing: missing(t) })).sort((a, b) => Number(a.t.done) - Number(b.t.done) || a.missing - b.missing);
		const only = name == null && asked.length === 1 ? asked[0] : asked.length === 0 ? name : null;
		return {
			kind,
			tasks: ranked.map((r) => r.t),
			tags: only == null ? [] : this.tags.filter((t) => t.key !== place.tag && t.key.startsWith(only)).slice(0, MAX_PLACES),
			spaces: only == null || name != null ? [] : this.spaces.filter((s) => s.id !== place.space && tagKey(s.name).startsWith(only)).slice(0, MAX_PLACES),
			words: asked
		};
	}

	private isFor(t: Task, who: string): boolean {
		if (t.who === ME) return who === 'me' || who === 'io' || (this.firstName.trim() !== '' && personKey(this.firstName).startsWith(who));
		return t.who !== '' && personKey(t.who).startsWith(who);
	}

	/** The tasks with the most of [asked], a word few of them have counting more: "call the plumber again" finds the plumber. */
	private near(asked: string[], name: string | null): Task[] {
		const telling = [...new Set(asked.filter((w) => w.length > 3 || /^\d+$/.test(w)))];
		if (telling.length === 0) return [];
		const worth = new Map(telling.map((w) => [w, this.tasks.filter((t) => wordsFor(t).title.includes(w)).length <= FEW ? 4 : 2]));
		return this.tasks
			.map((t) => {
				const title = wordsFor(t).title;
				const score = telling.reduce((n, w) => n + (title.includes(w) ? worth.get(w)! : 0), 0);
				return { t, score: score + (name != null && name === this.keyOf(t) ? 1 : 0) };
			})
			.filter((x) => x.score >= NEAR_ENOUGH)
			.sort((a, b) => Number(a.t.done) - Number(b.t.done) || b.score - a.score)
			.slice(0, MAX_NEAR)
			.map((x) => x.t);
	}

	private progressMade: Map<TaskId, [number, number]> | null = null;

	/** How many of the subtasks of [task] are done, and how many there are; null without any. */
	progressOf(task: TaskId): [done: number, all: number] | null {
		if (!this.progressMade) {
			this.progressMade = new Map();
			for (const t of this.tasks) {
				if (t.parentId == null) continue;
				const p = this.progressMade.get(t.parentId);
				if (p) {
					p[0] += Number(t.done);
					p[1]++;
				} else this.progressMade.set(t.parentId, [Number(t.done), 1]);
			}
		}
		return this.progressMade.get(task) ?? null;
	}

	/** The subtasks of [task], in their order. */
	subtasksOf(task: TaskId): Task[] {
		return this.tasks.filter((t) => t.parentId === task);
	}
}
