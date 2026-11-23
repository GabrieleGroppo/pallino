<script lang="ts">
	import Icon from '$lib/ui/components/Icon.svelte';
	import { page } from '$app/state';
	import { sectionHref, type Scope, type Section } from '$lib/ui/navigation';
	import { paletteOf } from '$lib/ui/theme/palettes';
	import type { ShellUiState } from './ShellViewModel.svelte';
	import SpaceSelector from './SpaceSelector.svelte';

	let {
		ui,
		section,
		scope,
		onAdd,
		onSearch
	}: {
		ui: ShellUiState;
		/** The section shown, or null on a page of its own (a note, Profile). */
		section: Section | null;
		scope: Scope;
		onAdd: () => void;
		onSearch: (text: string) => void;
	} = $props();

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
	const shown = $derived(ui.spaces.filter((r) => scope.space == null || r.space.id === scope.space));
	/** The tasks and notes of the space chosen, or of them all. */
	const counts = $derived(ui.spaces.find((r) => r.space.id === scope.space)?.counts ?? ui.counts);
	const projects = $derived(shown.flatMap((r) => r.projects.map((p) => ({ ...p, space: r.space }))));
</script>

<nav aria-label="Main" class="sidebar">
	<SpaceSelector look="sidebar" />

	<div class="quick">
		<button class="add" onclick={onAdd} aria-keyshortcuts="n">
			<Icon name="plus" />Add<span class="hint">N</span>
		</button>
		<button class="search" aria-label="Search" title="Search (Ctrl K)" aria-keyshortcuts="Control+k" onclick={() => onSearch('')}><Icon name="search" /></button>
	</div>

	<div class="sections">
		{#each SECTIONS as s (s.id)}
			<a class="section" href={sectionHref(s.id, scope)} aria-current={section === s.id && library == null ? 'page' : undefined}>
				<Icon name={s.icon} size={22} />
				<span class="label">{s.label}</span>
				<span class="count">{counts[s.id]}</span>
			</a>
		{/each}
	</div>

	<div class="scroll">
		{#if projects.length > 0}
			<div class="group">
				<h2>Projects</h2>
				{#each projects as p (p.id)}
					<a
						class="row"
						href={sectionHref(target, { space: p.space.id, project: p.id })}
						aria-current={section != null && scope.project === p.id ? 'true' : undefined}
						title={scope.space == null ? p.space.name : undefined}
					>
						<span class="folder" style:--tone={paletteOf(p.space).container} style:--tone-low={paletteOf(p.space).main}><Icon name="folder" size={18} /></span>
						<span class="name">{p.name}</span><span class="count">{p.count}</span>
					</a>
				{/each}
			</div>
		{/if}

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
</style>
