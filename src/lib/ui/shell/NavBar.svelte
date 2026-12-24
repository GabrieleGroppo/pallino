<script lang="ts">
	import Icon from '$lib/ui/components/Icon.svelte';
	import { shell } from '$lib/ui/context';
	import { placeHref, type Section } from '$lib/ui/navigation';

	/** A phone's two places, at the bottom: a tap on the one shown goes back to its top. */
	let { section, page }: { section: Section | null; /** The page shown is the list itself, not one under it. */ page: boolean } = $props();
	const { line } = shell();

	const PLACES = [
		{ id: 'tasks', label: 'Tasks', icon: 'tasks' },
		{ id: 'notes', label: 'Notes', icon: 'notes' }
	] as const;

	function onclick(e: MouseEvent, id: Section) {
		if (!page || section !== id) return;
		e.preventDefault();
		document.querySelector('[data-page-scroll]')?.scrollTo({ top: 0, behavior: 'smooth' });
	}
</script>

<nav class="bottom" aria-label="Main">
	{#each PLACES as p (p.id)}
		<a href={placeHref(p.id, line.place)} aria-current={section === p.id ? 'page' : undefined} onclick={(e) => onclick(e, p.id)}>
			<span class="mark"><Icon name={p.icon} size={22} /></span>{p.label}
		</a>
	{/each}
</nav>

<style>
	.bottom {
		display: grid;
		grid-template-columns: 1fr 1fr;
		padding: 6px 12px calc(6px + var(--safe-bottom));
		border-top: 1px solid var(--line);
		background: var(--surface);
	}
	a {
		min-height: 52px;
		display: flex;
		flex-direction: column;
		align-items: center;
		justify-content: center;
		gap: 3px;
		border-radius: 16px;
		color: var(--muted);
		text-decoration: none;
		font-size: 12.5px;
		font-weight: 500;
	}
	.mark {
		width: 60px;
		height: 30px;
		border-radius: 999px;
		display: grid;
		place-items: center;
	}
	a[aria-current] {
		color: var(--text);
		font-weight: 700;
	}
	a[aria-current] .mark {
		background: var(--neutral-container);
	}
</style>
