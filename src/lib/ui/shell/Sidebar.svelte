<script lang="ts">
	import { onDestroy } from 'svelte';
	import { countdownLabel } from '$lib/logic/focus/pomodoro';
	import Icon from '$lib/ui/components/Icon.svelte';
	import Wordmark from '$lib/ui/components/Wordmark.svelte';
	import { page } from '$app/state';
	import { shell } from '$lib/ui/context';
	import { PomodoroViewModel } from '$lib/ui/focus/PomodoroViewModel.svelte';
	import { keptView, sectionHref, type Scope, type Section } from '$lib/ui/navigation';
	import { paletteOf } from '$lib/ui/theme/palettes';
	import type { ShellUiState } from './ShellViewModel.svelte';
	import SpaceSelector from './SpaceSelector.svelte';
	import SpaceTree from './SpaceTree.svelte';
	import { projectIconName } from '$lib/ui/projects/projectIcons';

	/**
	 * The navigation beside the page: the space selector, the sections, and under them the projects of the space chosen
	 * there, or with all of them every space and its projects, whichever of them is shown. With [onclose] it is a phone's
	 * side menu, that closes: the spaces and their projects, and the settings. The rest is around the page there: Search
	 * and the trash in the header, the sections at the bottom, the + over the list.
	 */
	let {
		ui,
		section,
		scope,
		oncollapse,
		onclose
	}: {
		ui: ShellUiState;
		/** The section shown, or null on a page of its own (a note, Profile). */
		section: Section | null;
		scope: Scope;
		/** Leaves the page its room: a button beside the space selector. */
		oncollapse?: () => void;
		onclose?: () => void;
	} = $props();

	const { app, openAdd, openSearch, openNewSpace, selector } = shell();

	const pomodoro = new PomodoroViewModel(app);
	onDestroy(() => pomodoro.dispose());
	const timer = $derived(pomodoro.uiState);

	const SECTIONS: { id: Section; label: string; icon: string }[] = [
		{ id: 'tasks', label: 'Tasks', icon: 'tasks' },
		{ id: 'notes', label: 'Notes', icon: 'notes' }
	];

	/** The archive and the templates are Notes' own pages: there, Notes isn't the one shown. */
	const library = $derived(
		section === 'notes' ? (page.url.searchParams.get('templates') === '1' ? 'templates' : page.url.searchParams.get('archived') === '1' ? 'archive' : null) : null
	);
	// the projects are links of the section shown: on a note's page, Notes
	const target = $derived<Section>(section ?? (page.url.pathname.startsWith('/note') ? 'notes' : 'tasks'));
	/** The space chosen in the selector. */
	const chosen = $derived(ui.spaces.find((r) => r.space.id === selector.space) ?? null);
	const tree = $derived(onclose != null || selector.space == null || (ui.loaded && !chosen));
	/** The tasks and notes of the space shown, or of them all. */
	const counts = $derived(ui.spaces.find((r) => r.space.id === scope.space)?.counts ?? ui.counts);

	/** Where the tree leads: the page stays the same (its tab, its archive) in what is chosen, as with the selector. */
	const href = (to: Scope) => sectionHref(target, to, keptView(page.url));
</script>

<nav aria-label={onclose ? 'Spaces' : 'Main'} class="sidebar" class:menu={onclose}>
	{#if onclose}
		<div class="brand">
			<img class="logo" src="/icons/logo.svg" alt="" width="40" height="40" />
			<Wordmark height={30} />
			<button class="close" aria-label="Close the menu" onclick={onclose}><Icon name="close" size={22} /></button>
		</div>
	{:else}
		<div class="top">
			<SpaceSelector />
			{#if oncollapse}
				<button class="collapse" aria-label="Collapse the sidebar" title="Collapse the sidebar (B)" aria-expanded="true" onclick={oncollapse}><Icon name="sidebar" /></button>
			{/if}
		</div>

		<div class="quick">
			<button class="add" onclick={() => openAdd()} aria-keyshortcuts="n">
				<Icon name="plus" />Add<span class="hint">N</span>
			</button>
			<button class="search" aria-label="Search" title="Search (Ctrl K)" aria-keyshortcuts="Control+k" onclick={() => openSearch()}><Icon name="search" /></button>
		</div>

		<div class="sections">
			{#each SECTIONS as s (s.id)}
				<a class="section" href={sectionHref(s.id, scope)} aria-current={section === s.id && library == null ? 'page' : undefined}>
					<Icon name={s.icon} size={22} />
					<span class="label">{s.label}</span>
					<span class="count">{counts[s.id]}</span>
				</a>
			{/each}
			<!-- under the two, as wide as both and lower: the tomato's red while a focus goes on, its leaves' green in a break -->
			<a
				class="pomodoro"
				class:focus={timer.phase === 'focus'}
				class:break={timer.phase === 'break'}
				class:held={timer.phase != null && !timer.running}
				href="/pomodoro"
				title={timer.phase ? `${timer.phase === 'focus' ? 'Focus' : 'Break'}${timer.running ? '' : ', paused'}` : 'Pomodoro (G F)'}
				aria-current={page.url.pathname === '/pomodoro' ? 'page' : undefined}
			>
				<Icon name="tomato" size={20} /><span class="label">Pomodoro</span>
				{#if timer.phase}<span class="left">{countdownLabel(timer.left)}</span>{/if}
			</a>
		</div>

	{/if}

	<div class="scroll">
		{#if tree}
			<SpaceTree
				{ui}
				{section}
				{scope}
				{href}
				large={onclose != null}
				onNewSpace={() => {
					onclose?.();
					openNewSpace();
				}}
			/>
		{:else if chosen && chosen.projects.length > 0}
			<div class="group">
				<h2>Projects</h2>
				<a
					class="row"
					href={sectionHref(target, { space: chosen.space.id, project: null })}
					aria-current={section != null && scope.project == null && !scope.inbox ? 'true' : undefined}
				>
					<Icon name="layers" size={18} /><span class="name">All projects</span><span class="count">{chosen.count}</span>
				</a>
				<a class="row" href={sectionHref(target, { space: chosen.space.id, project: null, inbox: true })} aria-current={section != null && scope.inbox ? 'true' : undefined}>
					<Icon name="inbox" size={18} /><span class="name">Inbox</span><span class="count">{chosen.inbox}</span>
				</a>
				{#each chosen.projects as p (p.id)}
					<a class="row" href={sectionHref(target, { space: chosen.space.id, project: p.id })} aria-current={section != null && scope.project === p.id ? 'true' : undefined}>
						<span class="folder" style:--tone={paletteOf(chosen.space).container} style:--tone-low={paletteOf(chosen.space).main}><Icon name={projectIconName(p.icon)} size={18} /></span>
						<span class="name">{p.name}</span><span class="count">{p.count}</span>
					</a>
				{/each}
			</div>
		{/if}

		<!-- a phone has them in the header's menu -->
		{#if !onclose}
			<div class="group">
				<h2>Library</h2>
				<a class="row" href={sectionHref('notes', scope, { templates: '1' })} aria-current={library === 'templates' ? 'true' : undefined}
					><Icon name="template" size={18} /><span class="name">Templates</span></a
				>
				<a class="row" href={sectionHref('notes', scope, { archived: '1' })} aria-current={library === 'archive' ? 'true' : undefined}
					><Icon name="archive" size={18} /><span class="name">Archive</span></a
				>
				<a class="row" href="/trash" aria-current={page.url.pathname === '/trash' ? 'true' : undefined}><Icon name="trash" size={18} /><span class="name">Trash</span></a>
			</div>
		{/if}
	</div>

	<a class="profile" href="/profile" aria-current={page.url.pathname === '/profile' ? 'page' : undefined}>
		<span class="avatar">{ui.initials}</span>
		<span class="who">
			<span class="name">{ui.userName || 'You'}</span>
			<span class="sub">{#if ui.cloud}<Icon name="cloud" size={13} />{ui.cloud}{:else}Profile &amp; settings{/if}</span>
		</span>
		<Icon name="settings" size={18} />
	</a>
</nav>

<style>
	.sidebar {
		padding: 16px 12px 12px;
		display: flex;
		flex-direction: column;
		gap: 14px;
		color: var(--frame-text);
		height: 100%;
	}
	a {
		text-decoration: none;
	}
	.brand {
		display: flex;
		align-items: center;
		gap: 12px;
		padding: 0 0 2px 8px;
		color: var(--frame-title);
	}
	.logo {
		border-radius: 12px;
		flex: none;
	}
	.brand :global(svg[role='img']) {
		/* the words' middle, not the box's with the tail of its p, is the tile's */
		margin-top: 6px;
	}
	.close {
		margin-left: auto;
		width: 44px;
		height: 44px;
		border: 0;
		border-radius: 50%;
		background: none;
		color: var(--frame-muted);
		display: flex;
		align-items: center;
		justify-content: center;
		flex: none;
	}
	.close:active {
		background: var(--frame-raised);
	}
	.top {
		display: flex;
		align-items: center;
		gap: 4px;
	}
	.top > :global(.selector) {
		flex: 1;
	}
	.collapse {
		width: 40px;
		height: 40px;
		border: 0;
		border-radius: 50%;
		background: none;
		color: var(--frame-faint);
		display: flex;
		align-items: center;
		justify-content: center;
		flex: none;
	}
	.collapse:hover {
		background: var(--frame-raised);
		color: var(--frame-title);
	}
	.quick {
		display: flex;
		gap: 8px;
		padding: 0 2px;
	}
	.add {
		flex: 1;
		display: flex;
		align-items: center;
		gap: 10px;
		height: 44px;
		padding: 0 16px 0 14px;
		border-radius: 999px;
		border: 0;
		background: var(--frame-pill);
		color: var(--frame-on-pill);
		font-size: 15px;
		font-weight: 700;
	}
	.add:hover {
		background: var(--frame-pill-hover);
	}
	.hint {
		margin-left: auto;
		font-size: 12px;
		font-weight: 500;
		color: var(--frame-pill-faint);
		border: 1px solid color-mix(in srgb, var(--frame-pill-faint) 35%, transparent);
		border-radius: 6px;
		padding: 0 6px;
	}
	.search {
		width: 44px;
		height: 44px;
		border-radius: 50%;
		border: 0;
		background: var(--frame-raised);
		color: var(--frame-title);
		display: flex;
		align-items: center;
		justify-content: center;
		flex: none;
	}
	.search:hover {
		background: var(--frame-strong);
	}
	/* the app's two halves, one beside the other */
	.sections {
		display: grid;
		grid-template-columns: 1fr 1fr;
		gap: 8px;
		padding: 0 2px;
	}
	.section {
		position: relative;
		display: flex;
		flex-direction: column;
		gap: 10px;
		padding: 12px 14px;
		border-radius: 18px;
		background: var(--frame-deep);
		color: var(--frame-muted);
	}
	.section:hover {
		background: var(--frame-raised);
		color: var(--frame-title);
	}
	.section .label {
		font-size: 15px;
		font-weight: 700;
	}
	.section .count {
		position: absolute;
		top: 13px;
		right: 14px;
	}
	.section[aria-current] {
		background: var(--frame-strong);
		color: var(--frame-title);
	}
	.section[aria-current] .count {
		color: var(--frame-text);
	}
	.scroll {
		flex: 1;
		min-height: 0;
		overflow-y: auto;
		display: flex;
		flex-direction: column;
		gap: 18px;
		margin: 0 -4px;
		padding: 4px;
		scrollbar-width: thin;
		scrollbar-color: var(--frame-strong) transparent;
	}
	.group {
		display: flex;
		flex-direction: column;
		gap: 1px;
	}
	h2 {
		margin: 0;
		padding: 0 12px 6px;
		font-size: 12.5px;
		font-weight: 500;
		color: var(--frame-faint);
	}
	.row {
		display: flex;
		align-items: center;
		gap: 12px;
		min-height: 36px;
		padding: 0 12px;
		border-radius: 10px;
		color: var(--frame-muted);
		font-size: 14.5px;
		font-weight: 500;
	}
	.row:hover {
		background: var(--frame-hover);
		color: var(--frame-title);
	}
	.row[aria-current] {
		background: var(--frame-raised);
		color: var(--frame-title);
	}
	.name {
		min-width: 0;
		overflow: hidden;
		text-overflow: ellipsis;
		white-space: nowrap;
	}
	.row .name {
		flex: 1;
	}
	/* the space's pale tint on the charcoal, its colour on the grey of low colour */
	.folder {
		display: flex;
		color: var(--tone);
	}
	:global(:root[data-colour='low']) .folder {
		color: var(--tone-low);
	}
	.count {
		font-size: 13px;
		font-weight: 400;
		color: var(--frame-faint);
	}
	/* as the two above, lower and as wide as both; in the phase's colour while it goes (PomodoroScreen's), a tint of it paused */
	.pomodoro {
		--phase: #e5483b;
		grid-column: 1 / -1;
		display: flex;
		align-items: center;
		gap: 10px;
		height: 44px;
		padding: 0 14px;
		border-radius: 16px;
		background: var(--frame-deep);
		color: var(--frame-muted);
		transition: background-color 0.2s ease;
	}
	.pomodoro.break {
		--phase: #34a853;
	}
	.pomodoro:hover {
		background: var(--frame-raised);
		color: var(--frame-title);
	}
	.pomodoro[aria-current] {
		background: var(--frame-strong);
		color: var(--frame-title);
	}
	.pomodoro.focus,
	.pomodoro.break {
		background: var(--phase);
		color: #fff;
	}
	.pomodoro.focus:hover,
	.pomodoro.break:hover {
		background: color-mix(in srgb, var(--phase) 88%, black);
	}
	.pomodoro.held,
	.pomodoro.held:hover {
		background: color-mix(in srgb, var(--phase) 26%, var(--frame-deep));
		color: var(--frame-title);
	}
	.pomodoro .label {
		font-size: 15px;
		font-weight: 700;
	}
	.left {
		margin-left: auto;
		font-size: 14px;
		font-weight: 700;
		font-variant-numeric: tabular-nums;
	}
	.profile {
		display: flex;
		align-items: center;
		gap: 12px;
		padding: 8px 10px;
		border-radius: 14px;
		color: var(--frame-text);
	}
	.profile:hover,
	.profile[aria-current] {
		background: var(--frame-raised);
	}
	.avatar {
		width: 36px;
		height: 36px;
		border-radius: 50%;
		background: var(--frame-strong);
		color: var(--frame-title);
		display: flex;
		align-items: center;
		justify-content: center;
		font-weight: 700;
		font-size: 14px;
		flex: none;
	}
	.who {
		display: flex;
		flex-direction: column;
		min-width: 0;
		line-height: 1.3;
	}
	.profile .name {
		font-size: 14.5px;
		font-weight: 500;
	}
	.sub {
		font-size: 12.5px;
		color: var(--frame-faint);
		display: flex;
		align-items: center;
		gap: 4px;
	}
	.profile > :global(.ico) {
		margin-left: auto;
		color: var(--frame-faint);
	}
	/* a phone's: rows for a finger, and the room the phone keeps for itself */
	.menu {
		padding: calc(16px + var(--safe-top)) 12px calc(12px + var(--safe-bottom)) calc(12px + env(safe-area-inset-left, 0px));
	}
	.menu .scroll {
		margin: 0 -12px;
		padding: 4px 12px 12px;
		border-bottom: 1px solid color-mix(in srgb, var(--frame-outline) 35%, transparent);
		overscroll-behavior: contain;
	}
	.menu .profile {
		min-height: 60px;
		margin-top: -6px;
	}
</style>
