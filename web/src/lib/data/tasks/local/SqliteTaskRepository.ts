import { newTaskId, type NoteId, type SpaceId, type TaskId } from '$lib/data/ids';
import { noteHints, taskHints, type LocalStore } from '$lib/data/local/LocalStore';
import { deleteTask, insertTask, updateTask } from '$lib/data/local/codecs';
import type { Statement } from '$lib/data/local/protocol';
import type { ProjectRepository } from '$lib/data/projects/ProjectRepository';
import type { SpaceRepository } from '$lib/data/spaces/SpaceRepository';
import { personKey } from '$lib/data/spaces/Space';
import { settingsFromRows } from '$lib/data/settings/AppSettings';
import type { Relink } from '$lib/data/trash/Trash';
import { firstOccurrence } from '$lib/logic/tasks/recurrence';
import { partsOf } from '$lib/logic/time';
import { projectNameFrom } from '$lib/logic/tasks/TaskLanguage';
import { TASK_REF_OPEN, withRefRetitled, withRefUnlinked } from '$lib/logic/notes/noteTaskRefs';
import { completeOccurrence } from '$lib/logic/tasks/completion';
import { childrenOf, descendantsOf, movedToTomorrow, startsAt } from '$lib/logic/tasks/tasks';
import { ME, capTags, type NewTask, type Task } from '../Task';
import type { TaskRepository } from '../TaskRepository';

/** The tasks, in Room's tables (DataEditor's rules for each change). */
export class SqliteTaskRepository implements TaskRepository {
	constructor(
		private readonly store: LocalStore,
		private readonly projects: ProjectRepository,
		private readonly spaces: SpaceRepository
	) {}

	observeTasks() {
		return this.store.tasks;
	}

	observeTaskCounts() {
		return this.store.taskCounts;
	}

	observeNoteTasks(id: NoteId) {
		return this.store.noteTasks(id);
	}

	private async all(): Promise<Task[]> {
		return this.store.tasks.current();
	}

	private async write(changed: Task[], extra: Statement[] = []) {
		if (changed.length === 0 && extra.length === 0) return;
		// the blocks of a task renamed keep its new title, for where the task isn't (DataEditor.retitleTaskBlocks)
		const before = await this.all();
		const blocks: Statement[] = [];
		const notes: string[] = [];
		const titles = changed.length > 1 ? new Map(before.map(t => [t.id, t.title])) : null;
		for (const t of changed) {
			if ((titles ? titles.get(t.id) : before.find(x => x.id === t.id)?.title) === t.title) continue;
			const edits = await this.inBlocks(t.id, (body) => withRefRetitled(body, t.id, t.title));
			blocks.push(...edits.statements);
			notes.push(...edits.notes);
		}
		await this.store.write([...changed.flatMap(updateTask), ...extra, ...blocks], [...taskHints(changed.map((t) => t.id)), ...noteHints(notes)]);
	}

	/** What [change] makes of the texts of the notes with a block of task [id]: the statements, and those notes. */
	private async inBlocks(id: TaskId, change: (body: string) => string): Promise<{ statements: Statement[]; notes: string[] }> {
		const { rows } = await this.store.db.query('SELECT note_id, body FROM note_bodies WHERE instr(body, ?) > 0', [`${TASK_REF_OPEN}${id}|`]);
		const statements: Statement[] = [];
		const notes: string[] = [];
		for (const [noteId, body] of rows as [string, string][]) {
			const next = change(body);
			if (next === body) continue;
			statements.push({ sql: 'UPDATE note_bodies SET body = ? WHERE note_id = ? AND body = ?', bind: [next, noteId, body] });
			notes.push(noteId);
		}
		return { statements, notes };
	}

	/**
	 * Who [who] is in [space]: you (by "me" or your first name), a person of the space by name or by their only first
	 * name, or the name as typed, who then joins the space.
	 */
	private async resolvePerson(space: SpaceId, who: string): Promise<string> {
		const name = who.trim();
		if (name === '' || name === ME) return name;
		const settings = settingsFromRows(await this.store.settings.current());
		if (settings.firstName.trim() !== '' && personKey(name) === personKey(settings.firstName)) return ME;
		const people = (await this.store.spaces.current()).find((s) => s.id === space)?.people.map((p) => p.name) ?? [];
		const exact = people.find((p) => personKey(p) === personKey(name));
		if (exact) return exact;
		const byFirst = people.filter((p) => personKey(p.split(' ')[0]) === personKey(name));
		if (byFirst.length === 1) return byFirst[0];
		return (await this.spaces.addPerson(space, { name, role: '' })) ? name : '';
	}

	/** Store the intended day before a shorter month can hide it. Undo restores the original row verbatim. */
	private anchored(t: Task): Task {
		const r = t.recurrence;
		if (!r || (t.day != null && r.anchorDay != null)) return t;
		const day = t.day ?? firstOccurrence(r, this.store.clock.today());
		return { ...t, day, recurrence: { ...r, anchorDay: r.anchorDay ?? partsOf(day).dayOfMonth } };
	}

	async add(task: NewTask, projectToken?: string | null): Promise<Task> {
		const t = this.anchored({ ...task, id: newTaskId(), tags: capTags(task.tags) });
		// a new project beyond the space's ten: the task is saved without it
		if (projectToken) t.projectId = (await this.projects.ensure(t.space, projectNameFrom(projectToken)))?.id ?? t.projectId;
		// yours, when it doesn't say who it is for (DataEditor.addTask)
		t.who = await this.resolvePerson(t.space, t.who.trim() === '' ? ME : t.who);
		if (t.parentId) {
			// a subtask takes its parent's tags first and its project, if it has one
			const parent = (await this.all()).find((p) => p.id === t.parentId);
			if (parent) {
				t.tags = capTags([...parent.tags, ...t.tags]);
				t.projectId = parent.projectId ?? t.projectId;
				t.space = parent.space;
			}
		}
		await this.store.write(insertTask(t), taskHints([t.id], true));
		return t;
	}

	async update(task: Task): Promise<void> {
		const tasks = await this.all();
		const old = tasks.find((x) => x.id === task.id);
		if (!old) return;
		const rule = task.recurrence;
		const recurrence = rule && old.day !== task.day ? { ...rule, anchorDay: null } : rule;
		const t = this.anchored({ ...task, recurrence, tags: capTags(task.tags) });
		t.who = await this.resolvePerson(t.space, t.who);
		// moved to a later day or time, one started by hand is to do again, unless the same change starts it
		const was = startsAt(old);
		const now = startsAt(t);
		if (old.started && t.started && was != null && now != null && now > was) t.started = false;
		// subtasks that were in its project follow it to the new one, and all of them to a new space
		const changed = [t];
		for (const child of childrenOf(tasks, t.id)) {
			let c = child;
			if (old.projectId !== t.projectId && c.projectId === old.projectId) c = { ...c, projectId: t.projectId };
			if (old.space !== t.space) c = { ...c, space: t.space };
			if (c !== child) changed.push(c);
		}
		await this.write(changed);
	}

	async moveWithNote(note: NoteId, from: SpaceId, to: SpaceId): Promise<Task[]> {
		const beside = (await this.all()).filter((t) => t.space === from);
		const linked = new Set(beside.filter((t) => t.noteId === note).map((t) => t.id));
		const moved = beside.filter((t) => linked.has(t.id) || (t.parentId != null && linked.has(t.parentId)));
		const going = new Set(moved.map((t) => t.id));
		const there: Task[] = [];
		// one at a time: a person new to the space joins it once
		for (const t of moved)
			there.push({ ...t, space: to, projectId: null, parentId: t.parentId != null && going.has(t.parentId) ? t.parentId : null, who: await this.resolvePerson(to, t.who) });
		await this.write(there);
		return moved;
	}

	async toggle(id: TaskId): Promise<void> {
		const tasks = await this.all();
		const t = tasks.find((x) => x.id === id);
		if (!t) return;
		await this.write(t.done ? [{ ...t, done: false }] : completeOccurrence(tasks, id, this.store.clock.today()));
	}

	async completeTree(id: TaskId): Promise<void> {
		const tasks = await this.all();
		await this.write(completeOccurrence(tasks, id, this.store.clock.today(), true));
	}

	async restore(before: Task[]): Promise<void> {
		const known = new Set((await this.all()).map((t) => t.id));
		await this.write(before.filter((t) => known.has(t.id)));
	}

	async setStarted(id: TaskId, started: boolean): Promise<void> {
		const t = (await this.all()).find((x) => x.id === id);
		if (!t || t.done || t.started === started) return;
		await this.write([{ ...t, started }]);
	}

	async moveToTomorrow(id: TaskId): Promise<void> {
		const t = (await this.all()).find((x) => x.id === id);
		if (t) await this.write([this.anchored(movedToTomorrow(t, this.store.clock.today()))]);
	}

	async setParent(child: TaskId, parent: TaskId | null): Promise<boolean> {
		const tasks = await this.all();
		const c = tasks.find((x) => x.id === child);
		if (!c) return false;
		if (parent == null) {
			await this.write([{ ...c, parentId: null }]);
			return true;
		}
		const p = tasks.find((x) => x.id === parent);
		// two levels: the parent is top-level, the child has no subtasks of its own
		if (!p || p.id === c.id || p.parentId != null || childrenOf(tasks, c.id).length > 0) return false;
		await this.write([{ ...c, parentId: p.id, space: p.space, tags: capTags([...p.tags, ...c.tags]), projectId: p.projectId ?? c.projectId }]);
		return true;
	}

	async attachToNote(task: TaskId, note: NoteId | null): Promise<void> {
		const t = (await this.all()).find((x) => x.id === task);
		if (t) await this.write([{ ...t, noteId: note }]);
	}

	private async toTrash(gone: Task[], relinks: Relink[], changed: Task[], label: string): Promise<number | null> {
		if (gone.length === 0) return null;
		const tasks = await this.all();
		const { id, statement } = await this.store.trashEntry({
			label,
			tasks: gone,
			taskIndex: Math.max(0, tasks.findIndex((t) => t.id === gone[0].id)),
			notes: [],
			noteIndex: 0,
			projects: [],
			projectIndex: 0,
			space: null,
			relinks
		});
		// the blocks of the tasks gone are plain to-dos again, ticked when the task was done (DataEditor.unlinkTaskBlocks)
		const blocks: Statement[] = [];
		const notes: string[] = [];
		for (const t of gone) {
			const edits = await this.inBlocks(t.id, (body) => withRefUnlinked(body, t.id, t.done));
			blocks.push(...edits.statements);
			notes.push(...edits.notes);
		}
		await this.store.write(
			[statement, ...gone.flatMap((t) => deleteTask(t.id)), ...changed.flatMap(updateTask), ...blocks],
			[...taskHints([...gone, ...changed].map((t) => t.id)), ...noteHints(notes)]
		);
		return id;
	}

	async deleteTree(id: TaskId): Promise<number | null> {
		const tasks = await this.all();
		const t = tasks.find((x) => x.id === id);
		if (!t) return null;
		return this.toTrash([t, ...descendantsOf(tasks, id)], [], [], `Task “${t.title}”`);
	}

	async deleteKeepingSubtasks(id: TaskId): Promise<number | null> {
		const tasks = await this.all();
		const t = tasks.find((x) => x.id === id);
		if (!t) return null;
		const children = childrenOf(tasks, id);
		return this.toTrash(
			[t],
			children.map((c) => ({ field: 'Parent', before: id, after: null, taskId: c.id, noteId: null })),
			children.map((c) => ({ ...c, parentId: null })),
			`Task “${t.title}”`
		);
	}
}
