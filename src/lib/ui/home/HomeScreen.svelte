<script lang="ts">
	import { DESKTOP_HOME, type HomeSection } from '$lib/data/settings/HomeSections';
	import type { Task } from '$lib/data/tasks/Task';
	import { firstDay } from '$lib/logic/tasks/homeTasks';
	import { progressById, statusAt } from '$lib/logic/tasks/tasks';
	import { dateLabel } from '$lib/logic/time';
	import SpaceIcon from '$lib/ui/spaces/SpaceIcon.svelte';
	import Icon from '$lib/ui/components/Icon.svelte';
	import { shell } from '$lib/ui/context';
	import { ALL, taskHref } from '$lib/ui/navigation';
	import NoteRow from '$lib/ui/notes/NoteRow.svelte';
	import WorkspaceFolders from '$lib/ui/shell/WorkspaceFolders.svelte';
	import WorkspaceBar from '$lib/ui/shell/WorkspaceBar.svelte';
	import TaskPanel from '$lib/ui/tasks/TaskPanel.svelte';
	import { inList } from '$lib/ui/tasks/taskView.svelte';
	import { spaceStyle } from '$lib/ui/theme/palettes';
	import HomeChoices from './HomeChoices.svelte';
	import { LOOKS, useHome, type HomePart } from './useHome.svelte';

	/** A computer's Home: the folders, then the parts chosen, the tasks on the left and the notes on the right. */
	const { app, openAdd } = shell();
	const home = useHome(DESKTOP_HOME);
	const { model, select } = home;
	const { spaces, projects } = $derived(home);
	const allTasks = $derived(model.uiState.allTasks);
	const progress = $derived(progressById(allTasks));
	let panel: ReturnType<typeof TaskPanel>;
	let choosing = $state(false);

	const today = $derived(model.uiState.rows.flatMap((row) => (row.kind === 'task' && !row.task.done ? [row.task] : [])));
	const parts = $derived(
		// today's as Tasks lists them, with its filters
		home.parts.map((part) => (part.key === 'today' ? { ...part, count: `${model.uiState.openCount} open`, tasks: today.slice(0, 5), none: 'No open tasks for today.' } : part))
	);
	const isNotes = (part: HomePart) => part.key === 'recent' || part.key === 'unfinished';
	/** The tasks beside the notes; parts of one kind alone take both sides in turn. */
	const columns = $derived.by(() => {
		const sides = [parts.filter((p) => !isNotes(p)), parts.filter(isNotes)];
		return (sides.every((side) => side.length > 0) ? sides : [parts.filter((_, i) => i % 2 === 0), parts.filter((_, i) => i % 2 === 1)]).filter((side) => side.length > 0);
	});
</script>

{#snippet taskRow(task: Task, key: HomeSection)}
	{@const space = spaces.get(task.space)}
	{@const project = task.projectId ? projects.get(task.projectId) : undefined}
	{@const steps = progress.get(task.id)}
	{@const day = key === 'today' ? null : firstDay(task)}
	<div class="task" data-task={task.id} style={spaceStyle(space)}>
		<button class="complete" aria-label={`Complete “${task.title}”`} onclick={() => panel.toggle(task)}>
			<span class:progress={statusAt(task, app.clock.now()) === 'InProgress'}><Icon name="check" size={14} strokeWidth={3} /></span>
		</button>
		<a
			class="task-link"
			href={inList(taskHref({ space: task.space, project: task.projectId }, task.id, key === 'today' ? { when: 'today' } : {}))}
			aria-haspopup="dialog"
			onclick={(e) => {
				if (e.button !== 0 || e.ctrlKey || e.metaKey || e.shiftKey || e.altKey) return;
				e.preventDefault();
				select(task.id);
			}}
		>
			<span class="task-label">
				<span>{task.title}</span>
				<small>{#if space}<SpaceIcon {space} size={13} />{space.name}{/if}{#if project}{' / '}{project.name}{/if}</small>
			</span>
			{#if steps}
				<span class="meta"><Icon name="subtask" size={14} />{steps[0]}/{steps[1]}</span>
			{/if}
			{#if day != null}<span class="meta" class:late={key === 'overdue'}><Icon name="calendar" size={14} />{dateLabel(day)}</span>
			{:else if task.time}<span class="meta"><Icon name="clock" size={14} />{task.time}</span>{/if}
		</a>
	</div>
{/snippet}

<WorkspaceBar section="home" scope={ALL} />

<div class="home">
	<div class="content">
		<header class="heading">
			<div>
				<h1>Home</h1>
				{#if home.loaded}<p>{dateLabel(home.today)}</p>{/if}
			</div>
			<div class="heading-actions">
				<button class="choose" aria-label="Choose what to show" title="Choose what to show" onclick={() => (choosing = true)}><Icon name="filters" size={18} /></button>
				<button class="new" onclick={() => openAdd()}><Icon name="plus" size={18} />Add</button>
			</div>
		</header>

		{#if home.loaded}
			{#if home.folders}<WorkspaceFolders section="home" />
			{:else if home.nothing}
				<p class="nothing">{home.nothing} <button onclick={() => (choosing = true)}>Choose what to show</button></p>
			{/if}
			<div class="overview" class:single={columns.length === 1}>
				{#each columns as column, i (i)}
					<div class="column">
						{#each column as part (part.key)}
							<section aria-labelledby={`home-${part.key}`}>
								<div class="section-head">
									<h2 id={`home-${part.key}`}>{part.label}{#if part.count}{' '}<span class="count">{part.count}</span>{/if}</h2>
									<a class="more" href={isNotes(part) ? LOOKS[part.key].href : inList(LOOKS[part.key].href)}>{LOOKS[part.key].open} <Icon name="chevronRight" size={15} /></a>
								</div>
								{#if part.tasks.length === 0 && part.notes.length === 0}<p class="empty">{part.none}</p>{/if}
								{#each part.tasks as task (task.id)}{@render taskRow(task, part.key)}{/each}
								{#each part.notes as note (note.id)}
									<NoteRow {note} space={spaces.get(note.space)} project={note.projectId ? projects.get(note.projectId) : undefined} showSpace />
								{/each}
							</section>
						{/each}
					</div>
				{/each}
			</div>
		{/if}
	</div>
</div>

<TaskPanel bind:this={panel} vm={model} onselect={select} />
<HomeChoices open={choosing} {home} onclose={() => (choosing = false)} />

<style>
	.home {
		flex: 1;
		min-height: 0;
		overflow-y: auto;
		scrollbar-gutter: stable both-edges;
	}
	.content {
		width: min(100% - var(--workspace-gutter) * 2, var(--workspace-content));
		margin-inline: auto;
		padding: clamp(24px, 5vh, 58px) 0 32px;
	}
	.heading, .section-head, .more, .task {
		display: flex;
		align-items: center;
	}
	.heading, .section-head { justify-content: space-between; gap: 12px; }
	h1 {
		font: 560 clamp(31px, 4vw, 46px)/1.07 var(--display-font);
		letter-spacing: -.038em;
		margin: 0 0 8px;
	}
	.heading p { margin: 0; color: var(--faint); font-size: 13px; }
	.nothing { margin: 0; padding: 56px 0; color: var(--muted); text-align: center; }
	.nothing button { padding: 4px; border: 0; background: none; color: var(--text); font-weight: 600; text-decoration: underline; text-underline-offset: 3px; }
	.heading-actions { display: flex; align-items: center; gap: 6px; }
	.choose {
		display: grid;
		place-items: center;
		width: 37px;
		height: 37px;
		padding: 0;
		border: 0;
		border-radius: 8px;
		background: transparent;
		color: var(--muted);
	}
	.choose:hover { background: var(--chip); color: var(--text); }
	.new {
		display: flex;
		align-items: center;
		gap: 6px;
		min-height: 37px;
		padding: 0 11px;
		border: 1px solid var(--accent);
		border-radius: 8px;
		background: var(--accent);
		color: var(--on-accent);
		font-size: 13px;
		font-weight: 570;
		white-space: nowrap;
	}
	.new:hover { background: color-mix(in srgb, var(--accent) 87%, var(--on-accent)); }
	.overview { display: grid; grid-template-columns: repeat(2, minmax(0, 1fr)); gap: 32px; margin-top: 26px; }
	.overview.single { grid-template-columns: minmax(0, 1fr); }
	.column { display: grid; align-content: start; gap: 26px; min-width: 0; }
	.section-head { min-height: 42px; border-bottom: 1px solid var(--line); }
	h2 { margin: 0; font-size: 15px; font-weight: 660; }
	.count { margin-inline-start: 4px; color: var(--faint); font-size: 12px; font-weight: 400; }
	.more { gap: 3px; white-space: nowrap; color: var(--muted); font-size: 13px; text-decoration: none; }
	.more:hover { text-decoration: underline; }
	.task { container-type: inline-size; border-bottom: 1px solid var(--line); }
	.task:hover, .task:focus-within { background: var(--workspace-toolbar); }
	.complete {
		flex: none;
		display: grid;
		place-items: center;
		width: 44px;
		height: 44px;
		padding: 0;
		border: 0;
		border-radius: 50%;
		background: transparent;
	}
	.complete span {
		display: grid;
		place-items: center;
		width: 21px;
		height: 21px;
		border: 1.5px solid var(--main);
		border-radius: 50%;
		color: transparent;
	}
	.complete .progress { background: linear-gradient(90deg, var(--main) 50%, var(--tint) 50%); }
	@media (hover: hover) {
		.complete:hover span { background: var(--tint); color: var(--ink); }
	}
	.complete:active span { background: var(--main); color: white; }
	.task-link {
		flex: 1;
		min-width: 0;
		display: flex;
		align-items: center;
		gap: 10px;
		min-height: 61px;
		padding: 10px 8px 10px 6px;
		text-decoration: none;
		color: var(--text);
	}
	.meta { display: flex; gap: 4px; align-items: center; color: var(--muted); font-size: 12px; white-space: nowrap; }
	.late { color: var(--danger); }
	.task-label { flex: 1; display: grid; min-width: 0; gap: 3px; font-size: 14px; font-weight: 620; }
	.task-label > * { overflow: hidden; white-space: nowrap; text-overflow: ellipsis; }
	.task-label small, .empty { color: var(--faint); font-size: 12px; font-weight: 400; }
	.task-label small :global(svg) { vertical-align: -2px; margin-right: 4px; }
	@container (max-width: 440px) {
		.task-link { flex-wrap: wrap; align-content: center; gap: 4px 8px; padding-inline: 3px; }
		.task-label { display: contents; }
		.task-label > span {
			flex-basis: 100%;
			display: -webkit-box;
			-webkit-box-orient: vertical;
			-webkit-line-clamp: 2;
			line-clamp: 2;
			white-space: normal;
			overflow-wrap: anywhere;
		}
		.task-label small { flex: 1; min-width: 0; }
		.meta { gap: 3px; }
	}
</style>
