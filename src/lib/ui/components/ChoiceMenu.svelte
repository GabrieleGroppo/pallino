<script lang="ts">
	import { tick } from 'svelte';
	import Icon from './Icon.svelte';

	/**
	 * A chip saying a choice ("Group by: Status") that opens its list under it: one chip in a header's row, where a row of
	 * chips of its own would make the header taller than the other views' (Tasks' board). The list has the keyboard
	 * (arrows, Esc) and gives it back to the chip; a click elsewhere closes it.
	 */
	let {
		caption,
		options,
		value,
		onpick
	}: {
		caption: string;
		options: { value: string; label: string }[];
		value: string;
		onpick: (value: string) => void;
	} = $props();

	let open = $state(false);
	let chip = $state<HTMLButtonElement>();
	let list = $state<HTMLDivElement>();
	let at = $state({ x: 0, y: 0 });
	const current = $derived(options.find((o) => o.value === value)?.label ?? '');

	async function toggle(e: MouseEvent) {
		if (open) {
			open = false;
			return;
		}
		const r = chip!.getBoundingClientRect();
		at = { x: r.left, y: r.bottom + 6 };
		open = true;
		await tick();
		if (!list) return;
		// inside the window
		at = { x: Math.max(8, Math.min(at.x, innerWidth - list.offsetWidth - 8)), y: at.y };
		// opened by the keyboard: its choice has the focus
		if (e.detail === 0) list.querySelector<HTMLElement>('[aria-checked="true"]')?.focus();
	}

	function pick(v: string) {
		open = false;
		chip?.focus();
		if (v !== value) onpick(v);
	}

	function onkeydown(e: KeyboardEvent) {
		// the list's keys are its own: not the page's (Tasks' arrows, Enter, V)
		e.stopPropagation();
		if (e.key === 'Escape') {
			e.preventDefault();
			open = false;
			chip?.focus();
			return;
		}
		if (e.key !== 'ArrowDown' && e.key !== 'ArrowUp') return;
		e.preventDefault();
		const all = [...(list?.querySelectorAll<HTMLElement>('button') ?? [])];
		const i = all.indexOf(document.activeElement as HTMLElement);
		all[(i + (e.key === 'ArrowDown' ? 1 : -1) + all.length) % all.length]?.focus();
	}
</script>

<svelte:window
	onpointerdown={(e) => {
		const t = e.target as Node;
		if (open && !list?.contains(t) && !chip?.contains(t)) open = false;
	}}
	onresize={() => (open = false)}
/>

<button bind:this={chip} class="chip" aria-label={`${caption}: ${current}`} aria-haspopup="menu" aria-expanded={open} onclick={toggle}>
	<span class="caption">{caption}</span><span class="value">{current}</span><Icon name="chevronDown" size={16} />
</button>
{#if open}
	<div bind:this={list} class="list" role="menu" tabindex="-1" aria-label={caption} style:left={`${at.x}px`} style:top={`${at.y}px`} {onkeydown}>
		{#each options as o (o.value)}
			<button role="menuitemradio" aria-checked={o.value === value} onclick={() => pick(o.value)}>
				<span class="tick">{#if o.value === value}<Icon name="check" size={16} />{/if}</span>{o.label}
			</button>
		{/each}
	</div>
{/if}

<style>
	/* as Chip, with what is chosen in it */
	.chip {
		height: 36px;
		padding: 0 10px 0 15px;
		border-radius: 999px;
		border: 1px solid var(--frame-outline);
		background: transparent;
		color: var(--frame-title);
		font-size: 14.5px;
		font-weight: 500;
		display: flex;
		align-items: center;
		gap: 6px;
		flex: none;
		white-space: nowrap;
		transition: background-color 0.12s ease;
	}
	.chip:hover,
	.chip[aria-expanded='true'] {
		background: var(--frame-hover);
	}
	.caption {
		color: var(--frame-muted);
	}
	.value {
		font-weight: 700;
	}
	.list {
		position: fixed;
		z-index: 20;
		min-width: 180px;
		padding: 6px;
		border-radius: 16px;
		background: var(--elevated);
		color: var(--text);
		box-shadow: var(--shadow-menu);
		display: flex;
		flex-direction: column;
		animation: list-in 0.12s cubic-bezier(0.2, 0.9, 0.3, 1);
	}
	.list:focus {
		outline: none;
	}
	@keyframes list-in {
		from {
			opacity: 0;
			transform: translateY(-4px);
		}
	}
	.list button {
		height: 38px;
		padding: 0 14px 0 8px;
		border: 0;
		border-radius: 10px;
		background: none;
		color: inherit;
		font: inherit;
		font-size: 14.5px;
		text-align: left;
		display: flex;
		align-items: center;
		gap: 8px;
	}
	.list button:hover,
	.list button:focus-visible {
		background: var(--chip);
		outline: none;
	}
	.list button[aria-checked='true'] {
		font-weight: 700;
	}
	.tick {
		width: 18px;
		display: grid;
		place-items: center;
		flex: none;
	}
</style>
