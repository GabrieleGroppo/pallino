<script lang="ts">
	import Icon from '$lib/ui/components/Icon.svelte';
	import { sectionHref, type Scope, type Section } from '$lib/ui/navigation';
	import { paletteOf } from '$lib/ui/theme/palettes';
	import type { ShellUiState } from './ShellViewModel.svelte';

	let {
		ui,
		section,
		scope,
		onAdd,
		onSearch,
		onNewSpace,
		onNavigate
	}: {
		ui: ShellUiState;
		/** The section shown, or null on a page of its own (a note, Profile). */
		section: Section | null;
		scope: Scope;
		onAdd: () => void;
		onSearch: (text: string) => void;
		onNewSpace: () => void;
		onNavigate: () => void;
	} = $props();

	const SECTIONS: { id: Section; label: string; icon: string }[] = [
		{ id: 'tasks', label: 'Tasks', icon: 'tasks' },
		{ id: 'notes', label: 'Notes', icon: 'notes' },
		{ id: 'lists', label: 'Lists', icon: 'lists' },
		{ id: 'bookmarks', label: 'Bookmarks', icon: 'bookmark' }
	];

	let collapsed = $state<Set<string>>(readCollapsed());

	function readCollapsed(): Set<string> {
		try {
			return new Set(JSON.parse(localStorage.getItem('pallino.collapsedSpaces') ?? '[]'));
		} catch {
			return new Set();
		}
	}

	function toggle(id: string) {
		const next = new Set(collapsed);
		if (next.has(id)) next.delete(id);
		else next.add(id);
		collapsed = next;
		try {
			localStorage.setItem('pallino.collapsedSpaces', JSON.stringify([...next]));
		} catch {
			// a private window: it is forgotten at reload
		}
	}

	// the spaces list where the section is: on a note's page, Notes
	const target = $derived<Section>(section ?? 'notes');
</script>

<nav aria-label="Main" class="sidebar">
	<div class="brand">
		<img src="/icons/icon-192.png" alt="" width="40" height="40" />
		<span>pallino</span>
	</div>

	<button class="add" onclick={onAdd} aria-keyshortcuts="n">
		<Icon name="plus" />Add<span class="hint">N</span>
	</button>

	<label class="search">
		<Icon name="search" size={18} />
		<span class="visually-hidden">Search</span>
		<input
			type="search"
			placeholder="Search"
			readonly
			onfocus={(e) => {
				(e.currentTarget as HTMLInputElement).blur();
				onSearch('');
			}}
			onkeydown={(e) => {
				if (e.key.length === 1) {
					e.preventDefault();
					onSearch(e.key);
				}
			}}
		/>
		<span class="hint">Ctrl K</span>
	</label>

	<div class="group">
		{#each SECTIONS as s (s.id)}
			<a
				class="section"
				href={sectionHref(s.id, scope)}
				aria-current={section === s.id ? 'page' : undefined}
				onclick={onNavigate}
			>
				<Icon name={s.icon} />{s.label}<span class="count">{ui.counts[s.id]}</span>
			</a>
		{/each}
	</div>

	<div class="group spaces">
		<div class="spaces-head">
			<span>SPACES</span>
			<button aria-label="New space" title="New space" onclick={onNewSpace}><Icon name="plus" size={16} /></button>
		</div>
		<a
			class="all"
			href={sectionHref(target, { space: null, project: null })}
			aria-current={section && scope.space == null ? 'true' : undefined}
			onclick={onNavigate}
		>
			<Icon name="layers" size={16} />All spaces<span class="count">{ui.allCount}</span>
		</a>
		{#each ui.spaces as row (row.space.id)}
			{@const open = !collapsed.has(row.space.id)}
			{@const current = section != null && scope.space === row.space.id && scope.project == null}
			<div class="space" class:current>
				{#if row.projects.length > 0}
					<button
						class="chevron"
						aria-label={`${open ? 'Collapse' : 'Expand'} ${row.space.name}`}
						aria-expanded={open}
						onclick={() => toggle(row.space.id)}
					>
						<Icon name={open ? 'chevronDown' : 'chevronRight'} size={16} />
					</button>
				{:else}
					<span class="chevron"></span>
				{/if}
				<a
					href={sectionHref(target, { space: row.space.id, project: null })}
					aria-current={current ? 'true' : undefined}
					onclick={onNavigate}
				>
					<span class="dot" style:--dot={paletteOf(row.space).container} style:--dot-low={paletteOf(row.space).main}></span>{row.space.name}<span class="count"
						>{row.count}</span
					>
				</a>
			</div>
			{#if open}
				{#each row.projects as p (p.id)}
					<a
						class="project"
						href={sectionHref(target, { space: row.space.id, project: p.id })}
						aria-current={section != null && scope.project === p.id ? 'true' : undefined}
						onclick={onNavigate}
					>
						<Icon name="folder" size={16} />{p.name}<span class="count">{p.count}</span>
					</a>
				{/each}
			{/if}
		{/each}
	</div>

	<a class="profile" href="/profile" onclick={onNavigate}>
		<span class="avatar">{ui.initials}</span>
		<span class="who">
			<span class="name">{ui.userName || 'You'}</span>
			<span class="sub">{#if ui.cloud}<Icon name="cloud" size={13} />{ui.cloud}{:else}Profile &amp; settings{/if}</span>
		</span>
		<Icon name="chevronRight" size={18} />
	</a>
</nav>

<style>
	.sidebar {
		box-sizing: border-box;
		padding: 24px 14px;
		display: flex;
		flex-direction: column;
		gap: 20px;
		color: var(--frame-text);
		height: 100%;
		overflow-y: auto;
		scrollbar-width: thin;
		scrollbar-color: var(--frame-strong) transparent;
	}
	.brand {
		display: flex;
		align-items: center;
		gap: 12px;
		padding: 0 10px;
	}
	.brand img {
		border-radius: 10px;
	}
	.brand span {
		font-size: 28px;
		font-weight: 700;
		letter-spacing: -0.5px;
		color: var(--frame-title);
	}
	.add {
		display: flex;
		align-items: center;
		gap: 12px;
		height: 48px;
		padding: 0 18px;
		border-radius: 999px;
		border: 0;
		background: var(--frame-pill);
		color: var(--frame-on-pill);
		font-size: 16px;
		font-weight: 500;
	}
	.add:hover {
		background: var(--frame-pill-hover);
	}
	.hint {
		margin-left: auto;
		font-size: 13px;
		color: var(--frame-pill-faint);
	}
	.search {
		display: flex;
		align-items: center;
		gap: 10px;
		height: 44px;
		padding: 0 16px;
		border-radius: 999px;
		background: var(--frame-raised);
		color: var(--frame-muted);
		cursor: text;
	}
	.search input {
		flex: 1;
		min-width: 0;
		border: 0;
		outline: none;
		background: transparent;
		color: var(--frame-title);
		font-size: 15px;
		cursor: text;
	}
	.search .hint {
		color: var(--frame-faint);
	}
	.group {
		display: flex;
		flex-direction: column;
		gap: 2px;
	}
	a {
		text-decoration: none;
	}
	.section {
		display: flex;
		align-items: center;
		gap: 14px;
		height: 42px;
		padding: 0 16px;
		border-radius: 999px;
		color: var(--frame-muted);
		font-size: 16px;
		font-weight: 500;
	}
	.section[aria-current],
	.all[aria-current],
	.space.current,
	.project[aria-current] {
		background: var(--frame-raised);
		color: var(--frame-title);
	}
	.section:hover,
	.all:hover,
	.project:hover,
	.space:hover {
		background: var(--frame-hover);
	}
	.count {
		margin-left: auto;
		font-size: 13px;
		font-weight: 400;
		color: var(--frame-faint);
	}
	[aria-current] .count,
	.current .count {
		color: var(--frame-muted);
	}
	.spaces-head {
		display: flex;
		align-items: center;
		justify-content: space-between;
		padding: 0 4px 6px 12px;
		font-size: 13px;
		font-weight: 500;
		letter-spacing: 0.4px;
		color: var(--frame-faint);
	}
	.spaces-head button,
	.chevron {
		width: 28px;
		height: 28px;
		border: 0;
		border-radius: 8px;
		background: transparent;
		color: var(--frame-faint);
		display: flex;
		align-items: center;
		justify-content: center;
		padding: 0;
	}
	.spaces-head button:hover {
		background: var(--frame-raised);
		color: var(--frame-title);
	}
	.all {
		display: flex;
		align-items: center;
		gap: 10px;
		height: 38px;
		padding: 0 12px 0 32px;
		border-radius: 12px;
		color: var(--frame-text);
		font-size: 15px;
		font-weight: 500;
	}
	.space {
		display: flex;
		align-items: center;
		border-radius: 12px;
	}
	.space .chevron {
		width: 32px;
		height: 38px;
		flex: none;
	}
	.space a {
		flex: 1;
		display: flex;
		align-items: center;
		gap: 10px;
		height: 38px;
		padding-right: 12px;
		color: var(--frame-text);
		font-size: 15px;
		font-weight: 500;
		min-width: 0;
	}
	/* the space's pale tint on the charcoal, its colour on the grey of low colour */
	.dot {
		width: 10px;
		height: 10px;
		border-radius: 50%;
		flex: none;
		background: var(--dot);
	}
	:global(:root[data-colour='low']) .dot {
		background: var(--dot-low);
	}
	.project {
		display: flex;
		align-items: center;
		gap: 10px;
		height: 36px;
		padding: 0 12px 0 52px;
		border-radius: 12px;
		color: var(--frame-muted);
		font-size: 15px;
	}
	.profile {
		margin-top: auto;
		display: flex;
		align-items: center;
		gap: 12px;
		padding: 8px 10px;
		border-radius: 16px;
		color: var(--frame-text);
	}
	.profile:hover {
		background: var(--frame-hover);
	}
	.avatar {
		width: 40px;
		height: 40px;
		border-radius: 50%;
		background: var(--frame-raised);
		color: var(--frame-title);
		display: flex;
		align-items: center;
		justify-content: center;
		font-weight: 700;
		font-size: 15px;
		flex: none;
	}
	.who {
		display: flex;
		flex-direction: column;
		gap: 2px;
		min-width: 0;
	}
	.name {
		font-size: 15px;
		font-weight: 500;
	}
	.sub {
		font-size: 13px;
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
