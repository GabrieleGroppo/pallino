<script lang="ts">
	import { onMount } from 'svelte';
	import Icon from '$lib/ui/components/Icon.svelte';
	import { ALL, spacesHref, type Scope, type Section } from '$lib/ui/navigation';
	import { paletteOf } from '$lib/ui/theme/palettes';
	import type { ShellUiState } from './ShellViewModel.svelte';

	/**
	 * Every space with its projects under it (first its inbox, what is in none of them), and what the section shown has in
	 * each. A space is closed and opened by its arrow, and stays so in this browser.
	 */
	let {
		ui,
		section,
		scope,
		href,
		large = false,
		onNewSpace
	}: {
		ui: ShellUiState;
		/** The section shown, or null on a page of its own: there, no row is the one shown. */
		section: Section | null;
		scope: Scope;
		/** Where a row leads. */
		href: (scope: Scope) => string;
		/** A phone's: rows for a finger. */
		large?: boolean;
		onNewSpace: () => void;
	} = $props();

	const COLLAPSED = 'pallino.collapsedSpaces';
	let collapsed = $state.raw<Set<string>>(readCollapsed());

	function readCollapsed(): Set<string> {
		try {
			return new Set(JSON.parse(localStorage.getItem(COLLAPSED) ?? '[]'));
		} catch {
			return new Set();
		}
	}

	function toggle(id: string) {
		const next = new Set(collapsed);
		if (!next.delete(id)) next.add(id);
		collapsed = next;
		try {
			localStorage.setItem(COLLAPSED, JSON.stringify([...next]));
		} catch {
			// a private window: it is forgotten at reload
		}
	}

	// the row shown, among many, is in sight
	let tree = $state<HTMLDivElement>();
	onMount(() => {
		const row = tree?.querySelector('[aria-current]');
		const box = tree?.parentElement;
		if (!row || !box) return;
		const at = row.getBoundingClientRect();
		const view = box.getBoundingClientRect();
		if (at.top < view.top || at.bottom > view.bottom) box.scrollTop += at.top - view.top - (view.height - at.height) / 2;
	});
</script>

<div class="tree" class:large bind:this={tree}>
	<div class="head">
		<h2>Spaces</h2>
		<a class="new" href={spacesHref(scope.space)} aria-label="Manage spaces" title="Manage spaces"><Icon name="edit" size={large ? 18 : 15} /></a>
		<button class="new" aria-label="New space" title="New space" onclick={onNewSpace}><Icon name="plus" size={large ? 20 : 16} /></button>
	</div>
	<div class="rows" role="group" aria-label="Spaces and projects">
		<a class="line all" href={href(ALL)} aria-current={section && scope.space == null ? 'true' : undefined}>
			<Icon name="layers" size={18} /><span class="name">All spaces</span><span class="count">{ui.allCount}</span>
		</a>
		{#each ui.spaces as row (row.space.id)}
			{@const open = !collapsed.has(row.space.id)}
			{@const current = section != null && scope.space === row.space.id && ((scope.project == null && !scope.inbox) || !open || row.projects.length === 0)}
			<div class="space" class:current>
				{#if row.projects.length > 0}
					<button class="arrow" class:open aria-label={`${open ? 'Close' : 'Open'} ${row.space.name}`} aria-expanded={open} onclick={() => toggle(row.space.id)}>
						<Icon name="chevronRight" size={18} />
					</button>
				{:else}
					<span class="arrow"></span>
				{/if}
				<a class="line" href={href({ space: row.space.id, project: null })} aria-current={current ? 'true' : undefined}>
					<span class="dot" style:--tone={paletteOf(row.space).container} style:--tone-low={paletteOf(row.space).main}></span>
					<span class="name">{row.space.name}</span><span class="count">{row.count}</span>
				</a>
			</div>
			{#if open && row.projects.length > 0}
				{@const inbox = section != null && scope.space === row.space.id && scope.inbox}
				<a class="line project" href={href({ space: row.space.id, project: null, inbox: true })} aria-current={inbox ? 'true' : undefined}>
					<Icon name="inbox" size={18} /><span class="name">Inbox</span><span class="count">{row.inbox}</span>
				</a>
				{#each row.projects as p (p.id)}
					<a class="line project" href={href({ space: row.space.id, project: p.id })} aria-current={section != null && scope.project === p.id ? 'true' : undefined}>
						<Icon name="folder" size={18} /><span class="name">{p.name}</span><span class="count">{p.count}</span>
					</a>
				{/each}
			{/if}
		{/each}
	</div>
</div>

<style>
	.rows {
		display: flex;
		flex-direction: column;
		gap: 1px;
	}
	.head {
		display: flex;
		align-items: center;
		padding: 0 4px 2px 12px;
	}
	h2 {
		flex: 1;
		margin: 0;
		font-size: 12.5px;
		font-weight: 500;
		color: var(--frame-faint);
	}
	.new,
	.arrow {
		border: 0;
		padding: 0;
		background: none;
		color: var(--frame-faint);
		display: flex;
		align-items: center;
		justify-content: center;
		flex: none;
	}
	.new {
		width: 28px;
		height: 28px;
		border-radius: 8px;
	}
	.arrow {
		width: 30px;
		height: 36px;
	}
	.arrow :global(.ico) {
		transition: transform 0.16s ease;
	}
	.arrow.open :global(.ico) {
		transform: rotate(90deg);
	}
	.line {
		flex: 1;
		min-width: 0;
		display: flex;
		align-items: center;
		gap: 10px;
		min-height: 36px;
		padding-right: 12px;
		border-radius: 10px;
		color: var(--frame-text);
		font-size: 14.5px;
		font-weight: 500;
		text-decoration: none;
	}
	.all {
		padding-left: 26px;
	}
	.project {
		padding-left: 46px;
		color: var(--frame-muted);
		font-weight: 400;
	}
	.space {
		display: flex;
		align-items: center;
		border-radius: 10px;
	}
	.name {
		flex: 1;
		min-width: 0;
		overflow: hidden;
		text-overflow: ellipsis;
		white-space: nowrap;
	}
	.count {
		font-size: 13px;
		font-weight: 400;
		color: var(--frame-faint);
	}
	/* the space's pale tint on the charcoal, its colour on the grey of low colour */
	.dot {
		width: 10px;
		height: 10px;
		border-radius: 50%;
		flex: none;
		background: var(--tone);
	}
	:global(:root[data-colour='low']) .dot {
		background: var(--tone-low);
	}
	@media (hover: hover) {
		.all:hover,
		.project:hover,
		.space:hover {
			background: var(--frame-hover);
		}
		.new:hover {
			background: var(--frame-raised);
		}
		.line:hover,
		.arrow:hover,
		.new:hover {
			color: var(--frame-title);
		}
	}
	.all[aria-current],
	.project[aria-current],
	.space.current {
		background: var(--frame-raised);
		color: var(--frame-title);
	}
	.project[aria-current] {
		font-weight: 500;
	}
	[aria-current] .count {
		color: var(--frame-muted);
	}

	/* for a finger */
	.large .rows {
		gap: 2px;
	}
	.large .head {
		padding-right: 2px;
	}
	.large h2 {
		font-size: 13.5px;
	}
	.large .new {
		width: 44px;
		height: 40px;
		border-radius: 12px;
	}
	.large .arrow {
		width: 36px;
		height: 46px;
	}
	.large .line {
		gap: 12px;
		min-height: 46px;
		border-radius: 14px;
		font-size: 16px;
	}
	.large .all {
		padding-left: 32px;
	}
	.large .project {
		min-height: 44px;
		padding-left: 58px;
		font-size: 15.5px;
	}
	.large .space {
		border-radius: 14px;
	}
	.large .count {
		font-size: 13.5px;
	}
	.large .all:active,
	.large .project:active,
	.large .space:has(a:active),
	.large .new:active {
		background: var(--frame-strong);
	}
</style>
