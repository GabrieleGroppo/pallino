<script lang="ts">
	import { PROJECT_ICONS } from '$lib/logic/projects/projectIcons';
	import Icon from '$lib/ui/components/Icon.svelte';
	import { projectIconName } from './projectIcons';

	/**
	 * The icons a project can have (ui/projects/ProjectIconGrid.kt), the one it has lit, and None: a click on one gives it
	 * ([onpick], "" for none). ← → ↑ ↓ go through them, Esc closes ([onclose]).
	 */
	let { name, icon, onpick, onclose }: { name: string; icon: string; onpick: (icon: string) => void; onclose: () => void } = $props();

	const COLUMNS = 6;
	const keys = ['', ...PROJECT_ICONS];
	let el = $state<HTMLDivElement>();
	$effect(() => {
		(el?.querySelector<HTMLButtonElement>('[aria-checked="true"]') ?? el?.querySelector('button'))?.focus();
	});

	function onkeydown(e: KeyboardEvent) {
		if (e.key === 'Escape') {
			e.preventDefault();
			e.stopPropagation();
			return onclose();
		}
		const by = { ArrowLeft: -1, ArrowRight: 1, ArrowUp: -COLUMNS, ArrowDown: COLUMNS }[e.key];
		if (by == null) return;
		const buttons = [...(el?.querySelectorAll<HTMLButtonElement>('button') ?? [])];
		const at = buttons.indexOf(document.activeElement as HTMLButtonElement);
		const next = buttons[Math.min(buttons.length - 1, Math.max(0, at + by))];
		if (next) {
			e.preventDefault();
			next.focus();
		}
	}
</script>

<!-- svelte-ignore a11y_interactive_supports_focus -->
<div class="grid" role="radiogroup" aria-label={`Icon of ${name}`} bind:this={el} {onkeydown} style:--columns={COLUMNS}>
	{#each keys as key (key)}
		<button
			role="radio"
			aria-checked={icon === key}
			aria-label={key === '' ? 'No icon' : key}
			title={key === '' ? 'None' : key}
			class:on={icon === key}
			onclick={() => onpick(key)}><Icon name={key === '' ? 'folder' : projectIconName(key)} size={20} /></button
		>
	{/each}
</div>

<style>
	.grid {
		display: grid;
		grid-template-columns: repeat(var(--columns), 40px);
		gap: 4px;
		padding: 8px;
		border-radius: 16px;
		background: var(--elevated);
		box-shadow: 0 8px 24px rgba(0, 0, 0, 0.22);
		border: 1px solid var(--line);
	}
	button {
		width: 40px;
		height: 40px;
		display: grid;
		place-items: center;
		border: 0;
		border-radius: 12px;
		background: none;
		color: var(--text);
		cursor: pointer;
	}
	button:hover {
		background: color-mix(in srgb, var(--text) 8%, transparent);
	}
	button.on {
		background: var(--accent, var(--main));
		color: var(--on-accent, #fff);
	}
</style>
