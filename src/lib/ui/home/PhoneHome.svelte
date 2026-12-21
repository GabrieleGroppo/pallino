<script lang="ts">
	import { PHONE_HOME, type HomeSection } from '$lib/data/settings/HomeSections';
	import type { Task } from '$lib/data/tasks/Task';
	import { firstDay } from '$lib/logic/tasks/homeTasks';
	import { statusAt } from '$lib/logic/tasks/tasks';
	import { dateLabel } from '$lib/logic/time';
	import Icon from '$lib/ui/components/Icon.svelte';
	import { shell } from '$lib/ui/context';
	import { ALL, taskHref } from '$lib/ui/navigation';
	import NoteRow from '$lib/ui/notes/NoteRow.svelte';
	import WorkspaceBar from '$lib/ui/shell/WorkspaceBar.svelte';
	import SpaceIcon from '$lib/ui/spaces/SpaceIcon.svelte';
	import TaskPanel from '$lib/ui/tasks/TaskPanel.svelte';
	import { spaceStyle } from '$lib/ui/theme/palettes';
	import HomeChoices from './HomeChoices.svelte';
	import { LOOKS, useHome } from './useHome.svelte';

	/**
	 * A phone's Home (ui/home/HomeScreen.kt): what there is to do and what was written last, in the parts chosen from its
	 * end. The folders are in the path over it, not here.
	 */
	const { app, vm: shellVm } = shell();
	const home = useHome(PHONE_HOME);
	const { model, select } = home;
	const { spaces, projects } = $derived(home);
	let panel: ReturnType<typeof TaskPanel>;
	let choosing = $state(false);
</script>

{#snippet taskRow(task: Task, key: HomeSection)}
	{@const space = spaces.get(task.space)}
	{@const project = task.projectId ? projects.get(task.projectId) : undefined}
	{@const day = key === 'today' ? null : firstDay(task)}
	<div class="task" data-task={task.id} style={spaceStyle(space)}>
		<button class="complete" aria-label={`Complete “${task.title}”`} onclick={() => panel.toggle(task)}><span class:progress={statusAt(task, app.clock.now()) === 'InProgress'}></span></button>
		<a
			href={taskHref({ space: task.space, project: task.projectId }, task.id)}
			aria-haspopup="dialog"
			onclick={(e) => {
				if (e.button !== 0 || e.ctrlKey || e.metaKey || e.shiftKey || e.altKey) return;
				e.preventDefault();
				select(task.id);
			}}
		>
			<span class="words">
				<span class="title">{task.title}</span>
				<small>{#if space}<SpaceIcon {space} size={12} />{space.name}{/if}{#if project}{' / '}{project.name}{/if}</small>
			</span>
			{#if day != null}<span class="when" class:late={key === 'overdue'}>{dateLabel(day)}</span>
			{:else if task.time}<span class="when"><Icon name="clock" size={14} />{task.time}</span>{/if}
		</a>
	</div>
{/snippet}

<WorkspaceBar section="home" scope={ALL} />

<div class="home" data-page-scroll>
	<header>
		<div>
			<h1>Home</h1>
			{#if home.loaded}<p>{dateLabel(home.today)}</p>{/if}
		</div>
		<a class="avatar" href="/profile" aria-label="Profile & settings"><span>{#if shellVm.uiState.initials}{shellVm.uiState.initials}{:else}<Icon name="person" size={18} />{/if}</span></a>
	</header>

	{#if home.loaded}
		{#each home.parts as part (part.key)}
			{@const look = LOOKS[part.key]}
			<section aria-labelledby={`home-${part.key}`}>
				<div class="head">
					<span class="mark" style:color={look.colour}><Icon name={look.icon} size={20} /></span>
					<h2 id={`home-${part.key}`}>{part.label}</h2>
					{#if part.count}<span class="count">{part.count}</span>{/if}
					<a class="more" href={look.href}>{look.open}<Icon name="chevronRight" size={16} /></a>
				</div>
				{#each part.tasks as task (task.id)}{@render taskRow(task, part.key)}{/each}
				{#if part.notes.length > 0}
					<div class="notes">
						{#each part.notes as note (note.id)}
							<NoteRow {note} space={spaces.get(note.space)} project={note.projectId ? projects.get(note.projectId) : undefined} showSpace date={home.noteDate(note)} />
						{/each}
					</div>
				{/if}
				{#if part.tasks.length === 0 && part.notes.length === 0}<p class="none">{part.none}</p>{/if}
			</section>
		{:else}
			<p class="none">{home.nothing}</p>
		{/each}
		<button class="choose" onclick={() => (choosing = true)}><Icon name="filters" size={18} />Choose what to show</button>
	{/if}
</div>

<TaskPanel bind:this={panel} vm={model} onselect={select} />

<HomeChoices open={choosing} {home} onclose={() => (choosing = false)} />

<style>
	.home {
		flex: 1;
		min-height: 0;
		overflow-y: auto;
		/* the + is over the end of it */
		padding: 18px 0 100px;
		scrollbar-width: none;
	}
	header { display: flex; align-items: flex-start; justify-content: space-between; padding: 0 12px 0 20px; }
	h1 { margin: 0 0 4px; font: 560 34px/1.1 var(--display-font); letter-spacing: -.03em; }
	header p { margin: 0; color: var(--muted); font-size: 14px; }
	.avatar { display: grid; place-items: center; width: 48px; height: 48px; margin-top: -4px; text-decoration: none; }
	.avatar span {
		display: grid;
		place-items: center;
		width: 38px;
		height: 38px;
		border-radius: 50%;
		background: var(--neutral-container);
		color: var(--text);
		font-size: 14px;
		font-weight: 700;
	}
	section { margin-top: 20px; }
	.head {
		display: flex;
		align-items: center;
		gap: 8px;
		min-height: 46px;
		margin: 0 20px;
		border-bottom: 1px solid var(--line);
	}
	.mark { flex: none; display: flex; }
	h2 { margin: 0; font-size: 16px; font-weight: 700; }
	.count { color: var(--muted); font-size: 13px; }
	.more {
		display: flex;
		align-items: center;
		gap: 2px;
		min-height: 40px;
		margin: 0 -6px 0 auto;
		padding: 0 4px 0 8px;
		border-radius: 8px;
		color: var(--muted);
		font-size: 13.5px;
		font-weight: 500;
		white-space: nowrap;
		text-decoration: none;
	}
	.task { display: flex; align-items: center; margin: 0 12px; }
	/* from where the words start: the line goes with them, not with the circle */
	.task a { border-bottom: 1px solid var(--line); }
	.complete { flex: none; display: grid; place-items: center; width: 44px; height: 44px; margin: 0 4px; padding: 0; border: 0; border-radius: 50%; background: none; }
	.complete span { width: 22px; height: 22px; border: 2px solid var(--main); border-radius: 50%; background: var(--tint); }
	.complete .progress { background: linear-gradient(90deg, var(--main) 50%, var(--tint) 50%); }
	.complete:active span { background: var(--main); }
	.task a {
		flex: 1;
		min-width: 0;
		display: flex;
		align-items: center;
		gap: 12px;
		min-height: 61px;
		margin-right: 8px;
		padding: 9px 0;
		color: var(--text);
		text-decoration: none;
	}
	.words { flex: 1; min-width: 0; display: grid; gap: 2px; }
	.title {
		display: -webkit-box;
		-webkit-box-orient: vertical;
		-webkit-line-clamp: 2;
		line-clamp: 2;
		overflow: hidden;
		overflow-wrap: anywhere;
		font-size: 15px;
		font-weight: 550;
	}
	.words small { overflow: hidden; text-overflow: ellipsis; white-space: nowrap; color: var(--muted); font-size: 12.5px; }
	.words small :global(svg) { margin-right: 5px; vertical-align: -1px; }
	.when { flex: none; display: flex; align-items: center; gap: 4px; color: var(--muted); font-size: 13px; font-weight: 500; }
	.late { color: var(--danger); }
	.notes { display: grid; gap: 8px; margin: 12px 16px 0; }
	.none { margin: 0; padding: 14px 20px 0; color: var(--muted); font-size: 14px; }
	.choose {
		display: flex;
		align-items: center;
		gap: 8px;
		min-height: 44px;
		margin: 26px auto 0;
		padding: 0 16px 0 14px;
		border: 0;
		border-radius: 999px;
		background: var(--chip);
		font-size: 14px;
		font-weight: 500;
	}
</style>
