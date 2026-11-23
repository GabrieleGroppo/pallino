<script lang="ts">
	import Icon from '$lib/ui/components/Icon.svelte';
	import { shell } from '$lib/ui/context';
	import type { SpaceId } from '$lib/data/ids';
	import SpaceTile from './SpaceTile.svelte';

	/** The choices of the space selector: every space together, each one, and where to make or change them. */
	let {
		current,
		href,
		onpick,
		large = false
	}: {
		current: SpaceId | null;
		/** Where a choice leads: the page shown, in that space. */
		href: (space: SpaceId | null) => string;
		onpick: () => void;
		/** On a phone: rows for a finger. */
		large?: boolean;
	} = $props();

	const { vm, openNewSpace } = shell();
	const ui = $derived(vm.uiState);
	const tile = $derived(large ? 36 : 28);

	let box = $state<HTMLDivElement>();
	/** The arrows go through the rows, round and round. */
	function onkeydown(e: KeyboardEvent) {
		if (e.key !== 'ArrowDown' && e.key !== 'ArrowUp') return;
		e.preventDefault();
		const rows = [...(box?.querySelectorAll<HTMLElement>('a, button') ?? [])];
		const at = rows.indexOf(document.activeElement as HTMLElement);
		const step = e.key === 'ArrowDown' ? 1 : -1;
		rows[(at + step + rows.length) % rows.length]?.focus();
	}
</script>

<!-- svelte-ignore a11y_no_static_element_interactions (the arrows move between its links) -->
<div class="menu" class:large bind:this={box} {onkeydown}>
	<div class="spaces" role="group" aria-label="Spaces">
		<a href={href(null)} aria-current={current == null ? 'true' : undefined} onclick={onpick}>
			<SpaceTile space={null} size={tile} />
			<span class="name">All spaces</span>
			<span class="count">{ui.allCount}</span>
			<span class="mark">{#if current == null}<Icon name="check" size={18} />{/if}</span>
		</a>
		{#each ui.spaces as row (row.space.id)}
			<a href={href(row.space.id)} aria-current={current === row.space.id ? 'true' : undefined} onclick={onpick}>
				<SpaceTile space={row.space} size={tile} />
				<span class="name">{row.space.name}</span>
				<span class="count">{row.count}</span>
				<span class="mark">{#if current === row.space.id}<Icon name="check" size={18} />{/if}</span>
			</a>
		{/each}
	</div>
	<div class="more">
		<button
			onclick={() => {
				onpick();
				openNewSpace();
			}}><span class="icon"><Icon name="plus" size={18} /></span>New space</button
		>
		<a href="/profile#spaces" onclick={onpick}><span class="icon"><Icon name="settings" size={18} /></span>Manage spaces</a>
	</div>
</div>

<style>
	.menu {
		display: flex;
		flex-direction: column;
		color: var(--text);
	}
	.spaces,
	.more {
		display: flex;
		flex-direction: column;
		gap: 2px;
	}
	.more {
		border-top: 1px solid var(--line);
		margin-top: 6px;
		padding-top: 6px;
	}
	a,
	button {
		display: flex;
		align-items: center;
		gap: 12px;
		width: 100%;
		min-height: 42px;
		padding: 6px 8px;
		border: 0;
		border-radius: 12px;
		background: none;
		color: var(--text);
		font-size: 15px;
		text-align: left;
		text-decoration: none;
	}
	a:hover,
	button:hover,
	a:focus-visible,
	button:focus-visible {
		background: var(--chip);
		outline-offset: -2px;
	}
	.name {
		flex: 1;
		min-width: 0;
		font-weight: 500;
		overflow: hidden;
		text-overflow: ellipsis;
		white-space: nowrap;
	}
	[aria-current] .name {
		font-weight: 700;
	}
	.count {
		font-size: 13px;
		color: var(--faint);
	}
	.mark {
		width: 18px;
		display: flex;
	}
	.icon {
		width: 28px;
		display: flex;
		justify-content: center;
	}
	.more a,
	.more button {
		color: var(--muted);
		min-height: 38px;
	}
	.large a,
	.large button {
		min-height: 54px;
		gap: 16px;
		padding: 8px 12px;
		font-size: 16px;
		border-radius: 16px;
	}
	.large [aria-current] {
		background: var(--chip);
	}
	.large .icon {
		width: 36px;
	}
	.large .count {
		font-size: 14px;
	}
</style>
