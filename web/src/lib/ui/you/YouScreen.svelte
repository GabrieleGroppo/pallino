<script lang="ts">
	import type { SpaceShare } from '$lib/logic/pool/sections';
	import Icon from '$lib/ui/components/Icon.svelte';
	import { shell } from '$lib/ui/context';
	import { spacesHref } from '$lib/ui/navigation';
	import Page from '$lib/ui/shell/Page.svelte';
	import SpaceIcon from '$lib/ui/spaces/SpaceIcon.svelte';
	import { spaceStyle } from '$lib/ui/theme/palettes';

	/** The user's page: the tasks in numbers, and what there is to set up. */
	const { vm } = shell();
	const stats = $derived(vm.stats);
	const name = $derived([vm.settings.firstName, vm.settings.lastName].filter(Boolean).join(' ') || 'You');
	const places = $derived([
		{ href: spacesHref(), icon: 'layers', label: 'Spaces and people', what: 'Who you share with' },
		{ href: '/profile', icon: 'person', label: 'Profile and settings', what: 'Account, backup, looks' },
		{ href: '/connections', icon: 'link', label: 'Connections', what: 'API keys for other programs' },
		{ href: '/about', icon: 'info', label: 'About', what: `Version ${__APP_VERSION__}` }
	]);
</script>

{#snippet share(s: SpaceShare)}
	<li style={spaceStyle(s.space)} aria-label={`${s.space.name}, ${s.done} of ${s.all} done`}>
		<span class="of"><SpaceIcon space={s.space} size={16} /><b>{s.space.name}</b><small>{s.done} of {s.all} done</small></span>
		<span class="bar" aria-hidden="true"><i style:width={`${s.all > 0 ? (s.done / s.all) * 100 : 0}%`}></i></span>
	</li>
{/snippet}

<Page title={name} crumbs={[{ label: name }]} said={vm.cloud ?? 'On this browser only'}>
	<dl>
		<div><dt>today</dt><dd>{stats.today}</dd></div>
		<div class:late={stats.overdue > 0}><dt>overdue</dt><dd>{stats.overdue}</dd></div>
		<div><dt>to do</dt><dd>{stats.toDo}</dd></div>
		<div><dt>done</dt><dd>{stats.done}</dd></div>
	</dl>
	<!-- one space says no more than the numbers do -->
	{#if stats.spaces.length > 1}<ul class="shares">{#each stats.spaces as s (s.space.id)}{@render share(s)}{/each}</ul>{/if}
	<nav aria-label="Set up">
		{#each places as p (p.href)}
			<a href={p.href}>
				<span class="tile"><Icon name={p.icon} size={20} /></span>
				<span class="words"><b>{p.label}</b><small>{p.what}</small></span>
				<Icon name="chevronRight" size={18} />
			</a>
		{/each}
	</nav>
</Page>

<style>
	dl {
		margin: 0;
		display: grid;
		grid-template-columns: repeat(auto-fit, minmax(140px, 1fr));
		gap: 10px;
	}
	dl div {
		padding: 12px 16px;
		border-radius: 18px;
		background: var(--chip);
		display: flex;
		flex-direction: column-reverse;
	}
	dt {
		font-size: 14px;
		color: var(--muted);
	}
	dd {
		margin: 0;
		font-size: 26px;
		line-height: 32px;
		font-weight: 700;
		font-variant-numeric: tabular-nums;
	}
	.late dd {
		color: var(--danger);
	}
	.shares {
		margin: 0;
		padding: 0;
		list-style: none;
		display: flex;
		flex-direction: column;
		gap: 14px;
	}
	.of {
		display: flex;
		align-items: center;
		gap: 9px;
		margin-bottom: 7px;
	}
	.of b {
		flex: 1;
		min-width: 0;
		font-weight: 500;
		overflow: hidden;
		text-overflow: ellipsis;
		white-space: nowrap;
	}
	small {
		font-size: 14px;
		color: var(--muted);
	}
	.bar {
		display: block;
		height: 8px;
		border-radius: 999px;
		background: var(--tint);
		overflow: hidden;
	}
	.bar i {
		display: block;
		height: 100%;
		border-radius: 999px;
		background: var(--main);
	}
	nav {
		display: flex;
		flex-direction: column;
	}
	nav a {
		min-height: 64px;
		margin-inline: -10px;
		padding: 8px 10px;
		border-radius: 16px;
		text-decoration: none;
		display: flex;
		align-items: center;
		gap: 16px;
	}
	nav a:hover {
		background: var(--chip);
	}
	.tile {
		width: 40px;
		height: 40px;
		border-radius: 13px;
		background: var(--neutral-container);
		display: grid;
		place-items: center;
	}
	.words {
		flex: 1;
		display: flex;
		flex-direction: column;
	}
	.words b {
		font-size: 16.5px;
		font-weight: 500;
	}
	nav > a > :global(.ico) {
		color: var(--faint);
	}
	@media (max-width: 860px) {
		dl {
			grid-template-columns: 1fr 1fr;
			gap: 8px;
		}
	}
</style>
