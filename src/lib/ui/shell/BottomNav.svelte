<script lang="ts">
	import { page } from '$app/state';
	import Icon from '$lib/ui/components/Icon.svelte';
	import { sectionHref, type Scope, type Section } from '$lib/ui/navigation';
	import { spaceStyle } from '$lib/ui/theme/palettes';
	import type { Space } from '$lib/data/spaces/Space';

	/** A phone's navigation, at the bottom as in the Android app (Components.kt, BottomNav): the sections, Search, Profile. */
	let { section, scope, space, onSearch }: { section: Section | null; scope: Scope; space: Space | null; onSearch: () => void } = $props();
	const profile = $derived(page.url.pathname === '/profile' || page.url.pathname === '/trash');
</script>

<nav aria-label="Main" class="bottom" class:neutral={!space} style={space ? spaceStyle(space) : undefined}>
	<a href={sectionHref('tasks', scope)} aria-current={section === 'tasks' ? 'page' : undefined}>
		<span class="spot"><Icon name="tasks" size={24} /></span>Tasks
	</a>
	<a href={sectionHref('notes', scope)} aria-current={section === 'notes' ? 'page' : undefined}>
		<span class="spot"><Icon name="notes" size={24} /></span>Notes
	</a>
	<button onclick={onSearch}><span class="spot"><Icon name="search" size={24} /></span>Search</button>
	<a href="/profile" aria-current={profile ? 'page' : undefined}><span class="spot"><Icon name="person" size={24} /></span>Profile</a>
</nav>

<style>
	.bottom {
		display: grid;
		grid-template-columns: repeat(4, 1fr);
		padding: 8px 4px calc(8px + var(--safe-bottom));
		background: var(--surface);
		border-top: 1px solid var(--line);
	}
	a,
	button {
		display: flex;
		flex-direction: column;
		align-items: center;
		gap: 3px;
		padding: 0;
		border: 0;
		background: none;
		color: var(--muted);
		font-size: 12px;
		font-weight: 500;
		text-decoration: none;
	}
	.spot {
		width: 60px;
		height: 32px;
		border-radius: 16px;
		display: flex;
		align-items: center;
		justify-content: center;
		transition: background-color 0.2s ease;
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
	button:active .spot {
		background: var(--chip);
	}
</style>
