<script lang="ts">
	import { tick } from 'svelte';
	import { page } from '$app/state';
	import type { SpaceId } from '$lib/data/ids';
	import Dialog from '$lib/ui/components/Dialog.svelte';
	import Icon from '$lib/ui/components/Icon.svelte';
	import { shell } from '$lib/ui/context';
	import { kindFrom, kindParam, sectionHref, sectionOf } from '$lib/ui/navigation';
	import { spaceStyle } from '$lib/ui/theme/palettes';
	import SpaceMenu from './SpaceMenu.svelte';
	import SpaceTile from './SpaceTile.svelte';

	/**
	 * Which space is shown, and the way to another: at the top of the sidebar, a list that drops under it; in a phone's
	 * header, a pill whose list comes up from the bottom. The page stays the same (its tab, its archive) in the space
	 * chosen.
	 */
	let { look }: { look: 'sidebar' | 'pill' } = $props();

	const { vm, selector } = shell();
	const ui = $derived(vm.uiState);
	const section = $derived(sectionOf(page.url.pathname));
	// on a note's page or in Profile the selector leads to the notes or the tasks of a space
	const target = $derived(section ?? (page.url.pathname.startsWith('/note') ? 'notes' : 'tasks'));
	const row = $derived(ui.spaces.find((r) => r.space.id === selector.space) ?? null);
	const name = $derived(row?.space.name ?? 'All spaces');

	function href(space: SpaceId | null): string {
		const p = page.url.searchParams;
		const view: Record<string, string | null> =
			section === 'tasks'
				? { when: p.get('when') }
				: section === 'notes'
					? { kind: kindParam(kindFrom(page.url)), archived: p.get('archived'), templates: p.get('templates') }
					: {};
		return sectionHref(target, { space, project: null }, view);
	}

	let button = $state<HTMLButtonElement>();
	let box = $state<HTMLDivElement>();
	const close = () => (selector.open = false);

	// opened: the choice made is under the keyboard
	$effect(() => {
		if (!selector.open || look !== 'sidebar') return;
		void tick().then(() => (box?.querySelector<HTMLElement>('[aria-current]') ?? box?.querySelector<HTMLElement>('a'))?.focus());
	});

	function outside(e: PointerEvent) {
		if (look !== 'sidebar' || !selector.open) return;
		const at = e.target as Node;
		if (!box?.contains(at) && !button?.contains(at)) close();
	}

	function onkeydown(e: KeyboardEvent) {
		if (look !== 'sidebar' || !selector.open) return;
		// the keys are the list's: the arrows and Enter aren't the tasks' under it
		e.stopPropagation();
		if (e.key !== 'Escape') return;
		close();
		button?.focus();
	}
</script>

<svelte:window onpointerdown={outside} />

<!-- svelte-ignore a11y_no_static_element_interactions (the keys of the list, wherever in it) -->
<div class="selector {look}" {onkeydown}>
	<button
		bind:this={button}
		class="choice"
		aria-haspopup="true"
		aria-expanded={selector.open}
		aria-label={`Space: ${name}`}
		title={look === 'sidebar' ? 'Choose the space (S)' : undefined}
		onclick={() => (selector.open = !selector.open)}
	>
		{#if look === 'sidebar'}
			<SpaceTile space={row?.space ?? null} size={34} />
			<span class="words">
				<span class="name">{name}</span>
				<span class="sub">{row ? `${row.projects.length} ${row.projects.length === 1 ? 'project' : 'projects'}` : `${ui.spaces.length} ${ui.spaces.length === 1 ? 'space' : 'spaces'}`}</span>
			</span>
		{:else}
			{#if row}<span class="dot"></span>{:else}<Icon name="all" size={18} />{/if}
			<span class="name">{name}</span>
		{/if}
		<Icon name="unfold" size={18} />
	</button>

	{#if look === 'sidebar' && selector.open}
		<div class="drop" bind:this={box}>
			<SpaceMenu current={row?.space.id ?? null} {href} onpick={close} />
		</div>
	{/if}
</div>

{#if look === 'pill'}
	<Dialog open={selector.open} label="Choose the space" onclose={close} width={420}>
		<div class="sheet" style={spaceStyle(row?.space)}>
			<h2>Spaces</h2>
			<SpaceMenu current={row?.space.id ?? null} {href} onpick={close} large />
		</div>
	</Dialog>
{/if}

<style>
	.selector {
		position: relative;
		flex: none;
		min-width: 0;
	}
	.choice {
		display: flex;
		align-items: center;
		border: 0;
		color: var(--frame-title);
		text-align: left;
		min-width: 0;
	}
	.choice :global(.ico) {
		color: var(--frame-faint);
	}
	.sidebar .choice {
		width: 100%;
		gap: 12px;
		padding: 8px 10px;
		border-radius: 14px;
		background: transparent;
	}
	.sidebar .choice:hover,
	.sidebar .choice[aria-expanded='true'] {
		background: var(--frame-raised);
	}
	.words {
		flex: 1;
		min-width: 0;
		display: flex;
		flex-direction: column;
	}
	.sidebar .name {
		font-size: 16px;
		font-weight: 700;
		line-height: 1.25;
	}
	.name {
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
	.pill {
		max-width: 46vw;
	}
	.pill .choice {
		max-width: 100%;
		height: 40px;
		gap: 8px;
		padding: 0 10px 0 14px;
		border-radius: 999px;
		background: var(--frame-strong);
		font-size: 15px;
		font-weight: 500;
	}
	.pill .choice :global(.ico) {
		color: inherit;
	}
	.dot {
		width: 10px;
		height: 10px;
		border-radius: 50%;
		background: #fff;
		flex: none;
	}
	:global(:root[data-colour='low']) .dot {
		background: var(--main);
	}
	.sheet {
		padding: 4px 12px 16px;
	}
	h2 {
		margin: 0 0 10px;
		padding: 0 12px;
		font-size: 22px;
		font-weight: 500;
	}
</style>
