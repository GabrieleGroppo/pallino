<script lang="ts">
	import { onDestroy } from 'svelte';
	import type { NoteId, TaskId } from '$lib/data/ids';
	import type { NoteHeader } from '$lib/data/notes/Note';
	import { dateLabel } from '$lib/logic/time';
	import SpaceIcon from '$lib/ui/spaces/SpaceIcon.svelte';
	import Icon from '$lib/ui/components/Icon.svelte';
	import { shell } from '$lib/ui/context';
	import { ALL, sectionHref, taskHref } from '$lib/ui/navigation';
	import NoteRow from '$lib/ui/notes/NoteRow.svelte';
	import { recentNotes } from '$lib/ui/notes/recentNotes';
	import WorkspaceFolders from '$lib/ui/shell/WorkspaceFolders.svelte';
	import WorkspaceBar from '$lib/ui/shell/WorkspaceBar.svelte';
	import TaskPanel from '$lib/ui/tasks/TaskPanel.svelte';
	import { TasksViewModel } from '$lib/ui/tasks/TasksViewModel.svelte';
	import { inList } from '$lib/ui/tasks/taskView.svelte';
	import { spaceStyle } from '$lib/ui/theme/palettes';

	const { app, openAdd } = shell();
	const tasks = new TasksViewModel(app);
	let panel: ReturnType<typeof TaskPanel>;

	function select(id: TaskId | null) {
		tasks.show(ALL, 'today', id, null);
	}

	select(null);
	onDestroy(() => tasks.dispose());

	let notes = $state.raw<NoteHeader[]>([]);
	let edits = $state.raw(new Map<NoteId, number>());
	$effect(() => app.notes.observeNoteHeaders().subscribe((headers) => (notes = headers)));
	$effect(() => app.notes.observeEdits().subscribe((values) => (edits = values)));
	const today = $derived(tasks.uiState);
	const open = $derived(today.rows.filter((row) => row.kind === 'task' && !row.task.done).slice(0, 5));
	const recent = $derived(recentNotes(notes.filter((note) => !note.archived && note.type !== 'template'), edits, 5));
	const spaces = $derived(new Map(today.spaces.map((space) => [space.id, space])));
	const projects = $derived(new Map(today.projects.map((project) => [project.id, project])));
	const todayHref = sectionHref('tasks', ALL, { view: 'list', when: 'today' });
</script>

<svelte:head><title>Home · Pallino</title></svelte:head>

<WorkspaceBar section="home" scope={ALL} />

<div class="home">
	<div class="content">
		<header class="heading">
			<div>
				<h1>Home</h1>
				{#if today.loaded}<p>{dateLabel(today.today)}</p>{/if}
			</div>
			<button class="new" onclick={() => openAdd()}><Icon name="plus" size={18} />Add</button>
		</header>

		<WorkspaceFolders section="home" />

		<div class="overview">
			<section aria-labelledby="home-today">
				<div class="section-head">
					<h2 id="home-today">Today <span class="count">{today.openCount} open</span></h2>
					<a class="more" href={todayHref}>Open Tasks <Icon name="chevronRight" size={15} /></a>
				</div>
				{#if today.loaded && open.length === 0}<p class="empty">No open tasks for today.</p>{/if}
				{#each open as row (row.key)}
					{#if row.kind === 'task'}
						{@const task = row.task}
						<div class="task" data-task={task.id} style={spaceStyle(row.space)}>
							<button class="complete" aria-label={`Complete “${task.title}”`} onclick={() => panel.toggle(task)}>
								<span class:progress={row.inProgress}><Icon name="check" size={14} strokeWidth={3} /></span>
							</button>
							<a
								class="task-link"
								href={inList(taskHref({ space: task.space, project: task.projectId }, task.id, { when: 'today' }))}
								aria-haspopup="dialog"
								onclick={(e) => {
									if (e.button !== 0 || e.ctrlKey || e.metaKey || e.shiftKey || e.altKey) return;
									e.preventDefault();
									select(task.id);
								}}
							>
								<span class="task-label">
									<span>{task.title}</span>
									<small><SpaceIcon space={row.space} size={13} />{row.space.name}{#if row.projectName}{' / '}{row.projectName}{/if}</small>
								</span>
								{#if row.progress}
									<span class="meta"><Icon name="subtask" size={14} />{row.progress[0]}/{row.progress[1]}</span>
								{/if}
								{#if task.time}<span class="meta"><Icon name="clock" size={14} />{task.time}</span>{/if}
							</a>
						</div>
					{/if}
				{/each}
			</section>
			<section aria-labelledby="home-recent">
				<div class="section-head">
					<h2 id="home-recent">Recent notes</h2>
					<a class="more" href="/notes">Open Notes <Icon name="chevronRight" size={15} /></a>
				</div>
				{#if today.loaded && recent.length === 0}<p class="empty">No notes yet.</p>{/if}
				{#each recent as note (note.id)}
					<NoteRow {note} space={spaces.get(note.space)} project={note.projectId ? projects.get(note.projectId) : undefined} showSpace />
				{/each}
			</section>
		</div>
	</div>
</div>

<TaskPanel bind:this={panel} vm={tasks} onselect={select} />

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
	@media (max-width: 860px) {
		/* as Tasks' and Notes' on a phone: the titles at the same height */
		.content { padding-top: 22px; }
	}
	@media (max-width: 700px) {
		.overview { grid-template-columns: 1fr; gap: 22px; margin-top: 20px; }
		.heading { align-items: flex-start; }
		.new { padding-inline: 7px; }
		.new :global(svg) { width: 14px; }
	}
</style>
