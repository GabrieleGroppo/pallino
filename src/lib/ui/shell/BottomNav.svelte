<script lang="ts">
	import { goto } from '$app/navigation';
	import { page } from '$app/state';
	import Icon from '$lib/ui/components/Icon.svelte';
	import { sectionHref, type Scope, type Section } from '$lib/ui/navigation';
	import { spaceStyle } from '$lib/ui/theme/palettes';
	import type { Space } from '$lib/data/spaces/Space';

	/** Home and the two sections at the bottom of a phone. */
	let { section, scope, space, home = false }: { section: Section | null; scope: Scope; space: Space | null; home?: boolean } = $props();

	/**
	 * The tab shown, tapped again: its page goes back to the top; from there, out of the folder it is in (or of the plain
	 * list of the notes), to all of the section.
	 */
	function again(e: MouseEvent) {
		if (e.button !== 0 || e.ctrlKey || e.metaKey || e.shiftKey || e.altKey) return;
		e.preventDefault();
		const list = document.querySelector<HTMLElement>('[data-page-scroll]');
		if (list && list.scrollTop > 8) list.scrollTo({ top: 0, behavior: matchMedia('(prefers-reduced-motion: reduce)').matches ? 'auto' : 'smooth' });
		else if (section && page.url.search) void goto(sectionHref(section));
	}
</script>

<nav aria-label="Main" class="bottom" class:neutral={!space} style={space ? spaceStyle(space) : undefined}>
	<a href="/home" aria-current={home ? 'page' : undefined} onclick={home ? again : undefined}>
		<span class="spot"><Icon name="home" size={22} /></span>Home
	</a>
	<a href={sectionHref('tasks', scope)} aria-current={section === 'tasks' ? 'page' : undefined} onclick={section === 'tasks' ? again : undefined}>
		<span class="spot"><Icon name="tasks" size={24} /></span>Tasks
	</a>
	<a href={sectionHref('notes', scope)} aria-current={section === 'notes' ? 'page' : undefined} onclick={section === 'notes' ? again : undefined}>
		<span class="spot"><Icon name="notes" size={24} /></span>Notes
	</a>
</nav>

<style>
	.bottom {
		display: grid;
		grid-template-columns: repeat(3, minmax(0, 140px));
		justify-content: center;
		padding: 8px 4px calc(8px + var(--safe-bottom));
		background: var(--surface);
		border-top: 1px solid var(--line);
	}
	a {
		display: flex;
		flex-direction: column;
		align-items: center;
		gap: 3px;
		color: var(--muted);
		font-size: 12px;
		font-weight: 500;
		text-decoration: none;
	}
	.spot {
		width: 64px;
		height: 32px;
		border-radius: 16px;
		display: flex;
		align-items: center;
		justify-content: center;
		transition: background-color 0.2s ease;
	}
	/*
	 * An iPhone keeps 34 px for its home indicator, a line that takes the last 13 of them: the names go down toward it, as
	 * in its own bars, instead of staying over all of that room. (Android's, with its three buttons, is all taken.)
	 */
	@supports (-webkit-touch-callout: none) {
		.bottom {
			padding-bottom: max(8px, calc(var(--safe-bottom) - 10px));
		}
	}
	[aria-current] {
		color: var(--text);
		font-weight: 700;
	}
	[aria-current] .spot {
		background: var(--tint);
		color: var(--ink);
	}
	.neutral [aria-current] .spot {
		background: var(--neutral-container);
		color: var(--text);
	}
</style>
