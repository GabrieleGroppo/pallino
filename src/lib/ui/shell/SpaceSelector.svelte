<script lang="ts">
	import { tick } from 'svelte';
	import { page } from '$app/state';
	import type { SpaceId } from '$lib/data/ids';
	import Icon from '$lib/ui/components/Icon.svelte';
	import { shell } from '$lib/ui/context';
	import { keptView, sectionHref, sectionOf } from '$lib/ui/navigation';
	import SpaceMenu from './SpaceMenu.svelte';
	import SpaceIcon from '$lib/ui/spaces/SpaceIcon.svelte';

	/**
	 * Which space is shown, and the way to another: at the top of the sidebar, a list that drops under it. The page stays
	 * the same (its tab, its archive) in the space chosen. With all spaces, the sidebar's tree chooses what is shown, and
	 * the selector stays (routes/+layout.svelte). A phone has the tree alone, in its side menu.
	 */
	const { vm, selector } = shell();
	const ui = $derived(vm.uiState);
	const section = $derived(sectionOf(page.url.pathname));
	// on a note's page or in Profile the selector leads to the notes or the tasks of a space
	const target = $derived(section ?? (page.url.pathname.startsWith('/note') ? 'notes' : 'tasks'));
	const row = $derived(ui.spaces.find((r) => r.space.id === selector.space) ?? null);
	const name = $derived(row?.space.name ?? 'All spaces');

	const href = (space: SpaceId | null) => sectionHref(target, { space, project: null }, keptView(page.url));

	let button = $state<HTMLButtonElement>();
	let box = $state<HTMLDivElement>();
	const close = () => (selector.open = false);

	// opened: the choice made is under the keyboard
	$effect(() => {
		if (!selector.open) return;
		void tick().then(() => (box?.querySelector<HTMLElement>('[aria-current]') ?? box?.querySelector<HTMLElement>('a'))?.focus());
	});

	function outside(e: PointerEvent) {
		if (!selector.open) return;
		const at = e.target as Node;
		if (!box?.contains(at) && !button?.contains(at)) close();
	}

	function onkeydown(e: KeyboardEvent) {
		if (!selector.open) return;
		// the keys are the list's: the arrows and Enter aren't the tasks' under it
		e.stopPropagation();
		if (e.key !== 'Escape') return;
		close();
		button?.focus();
	}
</script>

<svelte:window onpointerdown={outside} />

<!-- svelte-ignore a11y_no_static_element_interactions (the keys of the list, wherever in it) -->
<div class="selector" {onkeydown}>
	<button
		bind:this={button}
		class="choice"
		aria-haspopup="true"
		aria-expanded={selector.open}
		aria-label={`Space: ${name}`}
		title="Choose the space (S)"
		onclick={() => (selector.open = !selector.open)}
	>
		<SpaceIcon space={row?.space ?? null} spaces={ui.spaces.map((r) => r.space)} frame size={30} />
		<span class="words">
			<span class="name">{name}</span>
			<span class="sub">{row ? `${row.projects.length} ${row.projects.length === 1 ? 'project' : 'projects'}` : `${ui.spaces.length} ${ui.spaces.length === 1 ? 'space' : 'spaces'}`}</span>
		</span>
		<Icon name="unfold" size={18} />
	</button>

	{#if selector.open}
		<div class="drop" bind:this={box}>
			<SpaceMenu current={row?.space.id ?? null} {href} onchoose={(space) => (selector.space = space)} onpick={close} />
		</div>
	{/if}
</div>

<style>
	.selector {
		position: relative;
		flex: none;
		min-width: 0;
	}
	.choice {
		display: flex;
		align-items: center;
		gap: 12px;
		width: 100%;
		min-width: 0;
		padding: 8px 10px;
		border: 0;
		border-radius: 14px;
		background: transparent;
		color: var(--frame-title);
		text-align: left;
	}
	.choice:hover,
	.choice[aria-expanded='true'] {
		background: var(--frame-raised);
	}
	.choice :global(.ico) {
		color: var(--frame-faint);
	}
	.words {
		flex: 1;
		min-width: 0;
		display: flex;
		flex-direction: column;
	}
	.name {
		font-size: 16px;
		font-weight: 700;
		line-height: 1.25;
		overflow: hidden;
		text-overflow: ellipsis;
		white-space: nowrap;
	}
	.sub {
		font-size: 12.5px;
		color: var(--frame-faint);
	}
	.drop {
		position: absolute;
		z-index: 30;
		top: calc(100% + 6px);
		left: 0;
		width: 300px;
		max-height: min(70vh, 560px);
		overflow-y: auto;
		padding: 8px;
		border-radius: 18px;
		background: var(--elevated);
		box-shadow: var(--shadow-menu);
		animation: drop 0.12s ease-out;
	}
	@keyframes drop {
		from {
			opacity: 0;
			transform: translateY(-6px);
		}
	}
</style>
