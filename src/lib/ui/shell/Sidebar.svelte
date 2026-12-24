<script lang="ts">
	import { page } from '$app/state';
	import { EVERYWHERE, type PoolPlace } from '$lib/logic/pool/Pool';
	import Icon from '$lib/ui/components/Icon.svelte';
	import Wordmark from '$lib/ui/components/Wordmark.svelte';
	import { shell } from '$lib/ui/context';
	import { placeHref, type Section } from '$lib/ui/navigation';
	import SpaceIcon from '$lib/ui/spaces/SpaceIcon.svelte';
	import { spaceStyle } from '$lib/ui/theme/palettes';

	/**
	 * Beside the page on a wide window: the two places, the spaces with what is in each, the projects of the one chosen, and
	 * the user. Folded ([folded]) it is their marks alone.
	 */
	let { section, list, folded, onfold }: { section: Section | null; /** The page is a list: what is chosen here is what it shows. */ list: boolean; folded: boolean; onfold: () => void } = $props();

	const { vm, openNewSpace } = shell();
	/** The places keep what is chosen; choosing leads to the place shown, or to the tasks. */
	const here = $derived<Section>(section ?? 'tasks');
	const place = $derived(vm.place);
	const href = (to: PoolPlace) => placeHref(here, to);
	const current = (on: boolean) => (list && on ? 'page' : undefined);

	const PLACES = [
		{ id: 'tasks', label: 'Tasks', icon: 'tasks' },
		{ id: 'notes', label: 'Notes', icon: 'notes' }
	] as const;
	const said = $derived([vm.settings.firstName, vm.settings.lastName].filter(Boolean).join(' ') || 'You');
	const fold = $derived(folded ? 'Open the sidebar' : 'Fold the sidebar');
</script>

<nav class="side" class:folded aria-label="Main">
	<div class="top">
		<a class="brand" href="/tasks" aria-label="Pallino: all tasks" title={folded ? 'Pallino' : undefined}>
			<img src="/icons/logo.svg" alt="" width="30" height="30" />
			{#if !folded}<Wordmark height={26} />{/if}
		</a>
		<button class="fold" aria-label={fold} title={`${fold} (B)`} aria-expanded={!folded} onclick={onfold}><Icon name="sidebar" size={19} /></button>
	</div>

	{#each PLACES as p (p.id)}
		<a class="row big" href={placeHref(p.id, place)} aria-current={section === p.id ? 'page' : undefined} title={folded ? p.label : undefined}>
			<Icon name={p.icon} size={20} /><span class="name">{p.label}</span>
		</a>
	{/each}

	<div class="spaces">
		<h2>Spaces</h2>
		<a class="row" href={href({ ...EVERYWHERE, tag: null })} aria-current={current(place.space == null && place.tag == null)} title={folded ? 'All spaces' : undefined}>
			<Icon name="layers" size={18} /><span class="name">All spaces</span><span class="count">{vm.countIn(here, null)}</span>
		</a>
		{#if place.space == null && place.tag != null}
			{@const tag = vm.pool.tag(place.tag)}
			{#if tag}
				<a class="row under" href={href(place)} aria-current={current(true)}><span class="name">#{tag.slug}</span><span class="count">{vm.countOf(here, tag, place)}</span></a>
			{/if}
		{/if}
		{#each vm.pool.spaces as s (s.id)}
			<div style={spaceStyle(s)}>
				<a class="row space" href={href({ space: s.id, tag: null })} aria-current={current(place.space === s.id && place.tag == null)} title={folded ? s.name : undefined}>
					<SpaceIcon space={s} size={18} /><span class="name">{s.name}</span><span class="count">{vm.countIn(here, s.id)}</span>
				</a>
				{#if place.space === s.id && !folded}
					{#each vm.pool.tagsIn({ space: s.id, tag: null }) as t (t.key)}
						<a class="row under" href={href({ space: s.id, tag: t.key })} aria-current={current(place.tag === t.key)}>
							<span class="name">#{t.slug}</span><span class="count">{vm.countOf(here, t, place)}</span>
						</a>
					{/each}
				{/if}
			</div>
		{/each}
		<button class="row quiet" onclick={openNewSpace} title={folded ? 'New space' : undefined}><Icon name="plus" size={18} /><span class="name">New space</span></button>
	</div>

	<a class="you" href="/you" aria-current={page.url.pathname === '/you' ? 'page' : undefined} title={folded ? said : undefined} aria-label={folded ? said : undefined}>
		<span class="face" aria-hidden="true">{vm.initials}</span>
		<span class="who"><span class="name">{said}</span>{#if vm.cloud}<small>{vm.cloud}</small>{/if}</span>
	</a>
</nav>

<style>
	.side {
		width: 236px;
		height: 100%;
		padding: 12px 10px;
		border-right: 1px solid var(--line);
		background: var(--backdrop);
		display: flex;
		flex-direction: column;
		gap: 2px;
	}
	.side.folded {
		width: 60px;
	}
	.top {
		display: flex;
		align-items: center;
		justify-content: space-between;
		min-height: 40px;
		margin-bottom: 8px;
	}
	.brand {
		padding: 3px 6px;
		border-radius: 10px;
		color: inherit;
		display: flex;
		align-items: center;
		gap: 9px;
	}
	/* the letters stand on the icon's middle: the wordmark has the tails of its p under them */
	.brand :global(svg) {
		margin-top: 5px;
	}
	.fold {
		width: 36px;
		height: 36px;
		border: 0;
		border-radius: 10px;
		background: none;
		color: var(--faint);
		display: grid;
		place-items: center;
	}
	.fold:hover {
		background: var(--frame-hover);
		color: var(--text);
	}
	a {
		text-decoration: none;
	}
	.row {
		width: 100%;
		min-height: 34px;
		padding: 0 10px;
		border: 0;
		border-radius: 10px;
		background: none;
		color: var(--text);
		font-size: 14.5px;
		font-weight: 500;
		text-align: left;
		display: flex;
		align-items: center;
		gap: 11px;
	}
	.big {
		min-height: 38px;
		font-size: 15px;
		font-weight: 600;
	}
	.row :global(.ico) {
		color: var(--muted);
	}
	.row:hover {
		background: var(--frame-hover);
	}
	.row[aria-current] {
		background: var(--neutral-container);
		font-weight: 700;
	}
	.space[aria-current],
	.space ~ .under[aria-current] {
		background: var(--tint);
		color: var(--ink);
	}
	.name {
		flex: 1;
		min-width: 0;
		overflow: hidden;
		text-overflow: ellipsis;
		white-space: nowrap;
	}
	.count {
		color: var(--faint);
		font-size: 13px;
		font-weight: 500;
		font-variant-numeric: tabular-nums;
	}
	.under {
		min-height: 31px;
		padding-left: 39px;
		font-size: 14px;
		color: var(--muted);
	}
	.quiet {
		color: var(--muted);
		font-weight: 400;
	}
	.spaces {
		flex: 1;
		min-height: 0;
		overflow-y: auto;
		scrollbar-width: none;
		margin: 14px 0 8px;
		display: flex;
		flex-direction: column;
		gap: 1px;
	}
	h2 {
		margin: 0 0 4px;
		padding: 0 10px;
		font-size: 12.5px;
		font-weight: 500;
		color: var(--faint);
	}
	.you {
		min-height: 50px;
		padding: 0 7px;
		border-radius: 12px;
		display: flex;
		align-items: center;
		gap: 10px;
	}
	.you:hover,
	.you[aria-current] {
		background: var(--frame-hover);
	}
	.face {
		width: 34px;
		height: 34px;
		border-radius: 50%;
		background: var(--neutral-container);
		font-size: 12.5px;
		font-weight: 700;
		display: grid;
		place-items: center;
		flex: none;
	}
	.who {
		min-width: 0;
		display: flex;
		flex-direction: column;
		font-weight: 500;
	}
	.who small {
		font-size: 12.5px;
		font-weight: 400;
		color: var(--muted);
	}
	/* folded: the marks, in the same places */
	.folded .name,
	.folded .count,
	.folded .who,
	.folded .under {
		display: none;
	}
	.folded h2 {
		visibility: hidden;
		white-space: nowrap;
	}
	.folded .row,
	.folded .you {
		padding: 0;
		justify-content: center;
	}
	.folded .top {
		flex-direction: column;
		gap: 4px;
	}
	.folded .brand {
		padding: 3px;
	}
</style>
