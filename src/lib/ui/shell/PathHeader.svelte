<script lang="ts" module>
	/** A step of the path: where it leads, unless it is the page itself. */
	export interface Crumb {
		label: string;
		href?: string;
		space?: Space | null;
	}
</script>

<script lang="ts">
	import type { Snippet } from 'svelte';
	import type { Space } from '$lib/data/spaces/Space';
	import { shell } from '$lib/ui/context';
	import { phone } from '$lib/ui/phone.svelte';
	import { spaceStyle } from '$lib/ui/theme/palettes';

	/**
	 * Where one is, as a path of plain links ("~ / tasks / University / #Thesis"), with what there is in a few words. At the
	 * right what the page can do ([actions]) and, on a phone, the user, where their page is; [before] is at its left.
	 */
	let { crumbs, said = '', before, actions }: { crumbs: Crumb[]; said?: string; before?: Snippet; actions?: Snippet } = $props();
	const { vm } = shell();
</script>

<header>
	{@render before?.()}
	<div class="where">
		<nav aria-label="Where you are">
			<ol>
				<li>
					<a href="/tasks" aria-label="All tasks">{#if phone.current}<img src="/icons/logo.svg" alt="" width="24" height="24" />{:else}~{/if}</a>
				</li>
				{#each crumbs as c, i (i)}
					<li class:last={i === crumbs.length - 1} style={c.space ? spaceStyle(c.space) : undefined} class:tinted={c.space}>
						<span class="sep" aria-hidden="true">/</span>
						{#if i === crumbs.length - 1}<h1 aria-current="page">{c.label}</h1>{:else}<a href={c.href}>{c.label}</a>{/if}
					</li>
				{/each}
			</ol>
		</nav>
		{#if said}<p>{said}</p>{/if}
	</div>
	{@render actions?.()}
	{#if phone.current}<a class="you" href="/you" aria-label="You: numbers, spaces and settings">{vm.initials}</a>{/if}
</header>

<style>
	header {
		display: flex;
		align-items: center;
		gap: 10px;
		min-height: 36px;
		flex: none;
	}
	.where {
		flex: 1;
		min-width: 0;
		display: flex;
		align-items: baseline;
		gap: 4px 14px;
	}
	nav {
		min-width: 0;
	}
	ol {
		margin: 0;
		padding: 0;
		list-style: none;
		display: flex;
		align-items: baseline;
		min-width: 0;
		font-size: 16px;
		white-space: nowrap;
	}
	li {
		display: flex;
		align-items: baseline;
		min-width: 0;
		flex: 0 1 auto;
	}
	li:first-child {
		flex: none;
	}
	/* on a phone, with no sidebar, the path starts from Pallino's icon */
	img {
		display: block;
		margin: -2px 0;
	}
	li:has(img) {
		align-self: center;
	}
	/* where one is stays whole; what is before it gives way */
	li.last {
		flex-shrink: 0.2;
	}
	.sep {
		margin: 0 6px;
		color: var(--faint);
		flex: none;
	}
	a,
	h1 {
		margin: 0;
		overflow: hidden;
		text-overflow: ellipsis;
		font-size: inherit;
	}
	a {
		color: var(--muted);
		text-decoration: none;
		border-radius: 4px;
	}
	a:hover {
		color: var(--text);
		text-decoration: underline;
		text-underline-offset: 3px;
	}
	h1 {
		font-weight: 700;
		letter-spacing: -0.005em;
	}
	.tinted a,
	.tinted h1 {
		color: var(--ink);
	}
	p {
		margin: 0;
		color: var(--muted);
		font-size: 14px;
		white-space: nowrap;
		overflow: hidden;
		text-overflow: ellipsis;
		flex: none;
	}
	.you {
		width: 40px;
		height: 40px;
		border-radius: 50%;
		background: var(--neutral-container);
		color: var(--text);
		font-size: 13.5px;
		font-weight: 700;
		display: grid;
		place-items: center;
		flex: none;
	}
	.you:hover {
		text-decoration: none;
	}
	@media (max-width: 860px) {
		header {
			min-height: 48px;
		}
		.where {
			flex-direction: column;
		}
		nav,
		p {
			max-width: 100%;
		}
		a {
			/* a finger's height */
			padding: 6px 0;
			margin: -6px 0;
		}
	}
</style>
