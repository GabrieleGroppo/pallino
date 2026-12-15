<script lang="ts">
	import type { NoteId, ProjectId, SpaceId, TaskId } from '$lib/data/ids';
	import type { NoteHeader } from '$lib/data/notes/Note';
	import type { Place } from '$lib/data/places/Place';
	import type { Project } from '$lib/data/projects/Project';
	import type { Space } from '$lib/data/spaces/Space';
	import { ME, capTags, type Recurrence, type Reminder, type RepeatUnit, type Task } from '$lib/data/tasks/Task';
	import { parseDuration, durationLabel } from '$lib/logic/tasks/durations';
	import { reminderLabel, timeOf } from '$lib/logic/tasks/reminders';
	import { formatTime } from '$lib/logic/tasks/TaskLanguage';
	import { parentCandidates, childrenOf } from '$lib/logic/tasks/tasks';
	import { isoDate, isoTime, parseIsoDate, parseIsoDateTime, partsOf } from '$lib/logic/time';
	import Dialog from '$lib/ui/components/Dialog.svelte';
	import { shell } from '$lib/ui/context';
	import { paletteOf, spaceStyle } from '$lib/ui/theme/palettes';
	import { colourOf } from '$lib/data/settings/AppSettings';

	let {
		task,
		spaces,
		projects,
		places,
		notes,
		allTasks,
		today,
		onsave,
		onclose
	}: {
		task: Task;
		spaces: Space[];
		projects: Project[];
		places: Place[];
		notes: NoteHeader[];
		allTasks: Task[];
		today: number;
		onsave: (t: Task) => void;
		onclose: () => void;
	} = $props();
	const { vm: shellVm } = shell();

	// the form starts from the task as it is; nothing is saved until Save
	// svelte-ignore state_referenced_locally (the form starts from the task as it was opened)
	const t0 = task;
	let title = $state(t0.title);
	let desc = $state(t0.desc);
	let space = $state<SpaceId>(t0.space);
	let project = $state<string>(t0.projectId ?? '');
	let day = $state(t0.day == null ? '' : isoDate(t0.day));
	let time = $state(timeOf(t0.time) == null ? '' : isoTime(timeOf(t0.time)!));
	let deadline = $state(t0.deadline == null ? '' : isoDate(t0.deadline));
	let deadlineTime = $state(timeOf(t0.deadlineTime) == null ? '' : isoTime(timeOf(t0.deadlineTime)!));
	let prio = $state(String(t0.prio));
	let duration = $state(t0.durationMinutes == null ? '' : String(t0.durationMinutes));
	let who = $state(t0.who);
	let tags = $state(t0.tags.map((x) => `#${x}`).join(' '));
	let location = $state(t0.location);
	let reminders = $state<Reminder[]>([...t0.reminders]);
	let newReminder = $state('');
	let customReminder = $state('');
	let repeat = $state<RepeatUnit | ''>(t0.recurrence?.unit ?? '');
	let interval = $state(t0.recurrence?.interval ?? 1);
	let fromCompletion = $state(t0.recurrence?.fromCompletion ?? false);
	let parent = $state<string>(t0.parentId ?? '');
	let note = $state<string>(t0.noteId ?? '');

	const spaceObj = $derived(spaces.find((s) => s.id === space) ?? spaces[0]);
	const spaceProjects = $derived(projects.filter((p) => p.space === space));
	const people = $derived(spaceObj?.people ?? []);
	const spaceNotes = $derived(notes.filter((n) => n.space === space && n.type !== 'template' && !n.archived));
	const parents = $derived(parentCandidates(allTasks, task.id).filter((p) => p.space === space));
	const hasChildren = $derived(childrenOf(allTasks, task.id).length > 0);
	const durationOptions = [15, 30, 45, 60, 90, 120, 180, 240];

	function addReminder(value: string) {
		if (value === 'custom') return;
		if (value.startsWith('before:')) reminders = [...reminders, { kind: 'before', minutes: Number(value.slice(7)) }];
		newReminder = '';
	}

	function addCustom() {
		const at = parseIsoDateTime(customReminder);
		if (at != null) reminders = [...reminders, { kind: 'at', time: at }];
		customReminder = '';
		newReminder = '';
	}

	function save(e: SubmitEvent) {
		e.preventDefault();
		const rule: Recurrence | null =
			repeat === ''
				? null
				: {
						unit: repeat,
						interval: repeat === 'Weekday' ? 1 : Math.min(999, Math.max(1, Math.floor(interval) || 1)),
						fromCompletion,
						anchorDay: repeat === 'Month' || repeat === 'Year' ? (day ? partsOf(parseIsoDate(day)!).dayOfMonth : null) : null
					};
		const minutes = duration === '' ? null : (parseDuration(duration, true) ?? task.durationMinutes);
		const parsedDay = parseIsoDate(day);
		onsave({
			...task,
			title: title.trim() || task.title,
			desc: desc.trim(),
			space,
			projectId: (project || null) as ProjectId | null,
			// a habit without a day starts today
			day: parsedDay ?? (rule ? today : null),
			time: time ? formatTime(time) : '',
			deadline: parseIsoDate(deadline),
			deadlineTime: deadline && deadlineTime ? formatTime(deadlineTime) : '',
			prio: Number(prio),
			durationMinutes: minutes,
			who,
			tags: capTags(
				tags
					.split(/[\s,]+/)
					.map((x) => x.replace(/^#/, '').trim())
					.filter(Boolean)
			),
			location: location.trim(),
			reminders,
			recurrence: rule,
			parentId: (parent || null) as TaskId | null,
			noteId: (note || null) as NoteId | null
		});
	}
</script>

<Dialog open label="Edit task" {onclose} width={720} tone={colourOf(shellVm.uiState.settings.appTheme) === 'low' ? undefined : paletteOf(spaceObj).main}>
	<form class="editor" onsubmit={save} style={spaceStyle(spaceObj)}>
		<header>
			<h2>Edit task</h2>
		</header>
		<div class="grid">
			<label class="wide">Title<input bind:value={title} required /></label>
			<label class="wide">Description<textarea bind:value={desc} rows="3"></textarea></label>
			<label
				>Space<select
					bind:value={space}
					onchange={() => {
						project = '';
						parent = '';
						note = '';
					}}
				>
					{#each spaces as s (s.id)}<option value={s.id}>{s.name}</option>{/each}
				</select></label
			>
			<label
				>Project<select bind:value={project}>
					<option value="">No project</option>
					{#each spaceProjects as p (p.id)}<option value={p.id}>{p.name}</option>{/each}
				</select></label
			>
			<label>Day<input type="date" bind:value={day} /></label>
			<label>Time<input type="time" bind:value={time} disabled={!day && !repeat} /></label>
			<label>Deadline<input type="date" bind:value={deadline} /></label>
			<label>Deadline time<input type="time" bind:value={deadlineTime} disabled={!deadline} /></label>
			<label
				>Priority<select bind:value={prio}>
					<option value="1">!!! Urgent</option>
					<option value="2">!! High</option>
					<option value="3">! Medium</option>
					<option value="4">No priority</option>
				</select></label
			>
			<label
				>Duration<select bind:value={duration}>
					<option value="">None</option>
					{#each durationOptions as m (m)}<option value={String(m)}>{durationLabel(m)}</option>{/each}
					{#if duration && !durationOptions.includes(Number(duration))}<option value={duration}>{durationLabel(Number(duration))}</option>{/if}
				</select></label
			>
			<label
				>Assigned to<select bind:value={who}>
					<option value="">Nobody</option>
					<option value={ME}>You</option>
					{#each people as p (p.name)}<option value={p.name}>{p.name}{p.role ? ` · ${p.role}` : ''}</option>{/each}
					{#if who && who !== ME && !people.some((p) => p.name === who)}<option value={who}>{who}</option>{/if}
				</select></label
			>
			<label
				>Place<input bind:value={location} list="known-places" placeholder="Home, Main library…" />
				<datalist id="known-places">{#each places as p (p.id)}<option value={p.name}></option>{/each}</datalist></label
			>
			<label class="wide">Tags <span class="hint">(three at most)</span><input bind:value={tags} placeholder="#exam #thesis" /></label>
			<fieldset class="wide">
				<legend>Reminders</legend>
				<div class="reminders">
					{#each reminders as r, i (i)}
						<span class="rem">{reminderLabel(r, today)}<button type="button" aria-label="Remove reminder" onclick={() => (reminders = reminders.filter((_, j) => j !== i))}>×</button></span>
					{/each}
					<select bind:value={newReminder} onchange={() => addReminder(newReminder)} aria-label="Add a reminder">
						<option value="">Add a reminder…</option>
						<option value="before:0">At its time</option>
						<option value="before:10">10 min before</option>
						<option value="before:60">1 h before</option>
						<option value="before:1440">1 day before</option>
						<option value="custom">At a moment…</option>
					</select>
					{#if newReminder === 'custom'}
						<input type="datetime-local" bind:value={customReminder} aria-label="Reminder moment" />
						<button type="button" class="small" onclick={addCustom}>Add</button>
					{/if}
				</div>
			</fieldset>
			<label
				>Repeat<select bind:value={repeat}>
					<option value="">Doesn't repeat</option>
					<option value="Day">Daily</option>
					<option value="Weekday">Weekdays</option>
					<option value="Week">Weekly</option>
					<option value="Month">Monthly</option>
					<option value="Year">Yearly</option>
				</select></label
			>
			{#if repeat && repeat !== 'Weekday'}
				<label>Every<input type="number" min="1" max="999" bind:value={interval} /></label>
			{/if}
			{#if repeat}
				<label class="check">Count from the completion date<input class="toggle" type="checkbox" bind:checked={fromCompletion} /></label>
			{/if}
			{#if !hasChildren}
				<label
					>Subtask of<select bind:value={parent}>
						<option value="">None (a task of its own)</option>
						{#each parents as p (p.id)}<option value={p.id}>{p.title}</option>{/each}
					</select></label
				>
			{/if}
			<label
				>Note<select bind:value={note}>
					<option value="">No note</option>
					{#each spaceNotes as n (n.id)}<option value={n.id}>{n.title}</option>{/each}
				</select></label
			>
		</div>
		<footer>
			<button type="button" class="ghost" onclick={onclose}>Cancel</button>
			<button type="submit" class="primary">Save</button>
		</footer>
	</form>
</Dialog>

<style>
	.editor {
		display: flex;
		flex-direction: column;
	}
	header {
		background: var(--main);
		color: #fff;
		padding: 20px 28px;
	}
	h2 {
		margin: 0;
		font-size: 24px;
	}
	.grid {
		padding: 20px 28px;
		display: grid;
		grid-template-columns: repeat(2, minmax(0, 1fr));
		gap: 14px 18px;
	}
	label,
	legend {
		display: flex;
		flex-direction: column;
		gap: 6px;
		font-size: 13px;
		color: var(--faint);
	}
	.wide {
		grid-column: 1 / -1;
	}
	.hint {
		display: inline;
	}
	input:not(.toggle),
	select,
	textarea {
		border: 1px solid transparent;
		background: var(--chip);
		border-radius: 12px;
		padding: 10px 14px;
		font-size: 15px;
		color: var(--text);
		min-width: 0;
	}
	input:disabled {
		opacity: 0.5;
	}
	textarea {
		resize: vertical;
	}
	fieldset {
		border: 0;
		padding: 0;
		margin: 0;
	}
	.reminders {
		display: flex;
		flex-wrap: wrap;
		gap: 8px;
		align-items: center;
		margin-top: 6px;
	}
	.rem {
		display: flex;
		align-items: center;
		gap: 4px;
		background: var(--tint);
		color: var(--ink);
		border-radius: 999px;
		padding: 4px 6px 4px 12px;
		font-size: 14px;
	}
	.rem button {
		border: 0;
		background: transparent;
		color: inherit;
		font-size: 16px;
		width: 22px;
		height: 22px;
		border-radius: 50%;
	}
	.check {
		flex-direction: row;
		align-items: center;
		justify-content: space-between;
		color: var(--text);
		font-size: 14px;
		--pick: var(--main);
		--on-pick: #fff;
	}
	footer {
		display: flex;
		justify-content: flex-end;
		gap: 10px;
		padding: 0 28px 24px;
	}
	.primary,
	.ghost,
	.small {
		height: 44px;
		padding: 0 22px;
		border-radius: 999px;
		border: 0;
		font-weight: 500;
		font-size: 15px;
	}
	.primary {
		background: var(--main);
		color: #fff;
	}
	.ghost {
		background: var(--chip);
	}
	.small {
		height: 36px;
		background: var(--chip);
	}
	@media (max-width: 860px) {
		header {
			padding: 0 24px 16px;
		}
		.grid {
			padding: 20px 20px 16px;
			gap: 14px 12px;
		}
		input:not(.toggle),
		select,
		textarea {
			min-height: 46px;
			border-radius: 14px;
			font-size: 16px;
		}
		/* Save stays in sight, under the fields that scroll */
		footer {
			position: sticky;
			bottom: 0;
			z-index: 1;
			padding: 12px 20px 16px;
			background: var(--elevated);
			border-top: 1px solid var(--line);
		}
		footer button {
			flex: 1;
			height: 50px;
		}
	}
	/* low colour: the header on the page's grey, its title in the space's ink */
	:global(:root[data-colour='low']) header {
		background: var(--backdrop);
		color: var(--ink);
	}
</style>
