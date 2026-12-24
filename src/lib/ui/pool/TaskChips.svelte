<script lang="ts">
	import { tick } from 'svelte';
	import type { Space } from '$lib/data/spaces/Space';
	import type { PoolTag } from '$lib/logic/pool/Pool';
	import type { PoolLine } from '$lib/logic/pool/PoolLine';
	import { isoDate, isoTime, parseIsoDate, parseIsoTime, type LocalDate, type LocalDateTime } from '$lib/logic/time';
	import Icon from '$lib/ui/components/Icon.svelte';
	import { MARK_HUES, taskParts, type PartChoice, type TaskPart } from './taskParts';
	import SmallMenu, { type SmallChoice } from './SmallMenu.svelte';

	/**
	 * All a task can have, on one row: each chip its name or, once the [line] says it, what it says. A click opens a small
	 * menu and a choice writes on the line what could be typed there ([onwrite]), the cursor staying where it is. With the
	 * keyboard, the row is one stop: the arrows go along it, Enter opens a chip, and a choice goes back to the words.
	 */
	let {
		line,
		tags,
		space,
		today,
		now,
		up = false,
		onwrite,
		onback
	}: {
		line: PoolLine;
		tags: PoolTag[];
		space: Space | null;
		today: LocalDate;
		now: LocalDateTime;
		up?: boolean;
		onwrite: (text: string) => void;
		/** Gives the cursor back to the words. */
		onback: () => void;
	} = $props();

	const parts = $derived(taskParts(line, tags, space, today, now));
	let row = $state<HTMLDivElement>();
	let open = $state<{ label: string; anchor: HTMLElement; keys: boolean } | null>(null);
	let picking = $state<{ label: string; pick: NonNullable<PartChoice['pick']> } | null>(null);
	/** The chip Tab stops at. */
	let stop = $state('Date');
	const part = $derived(parts.find((p) => p.label === open?.label) ?? null);

	function toggle(p: TaskPart, e: MouseEvent) {
		picking = null;
		// a click made by a key has no detail
		open = open?.label === p.label ? null : { label: p.label, anchor: e.currentTarget as HTMLElement, keys: e.detail === 0 };
	}

	function write(text: string) {
		open = picking = null;
		onwrite(text);
		onback();
	}

	const choices = $derived.by<SmallChoice[]>(() => {
		if (!part) return [];
		return [
			...part.choices().map((c) => ({
				label: c.label,
				on: c.on,
				onpick: () => {
					if (c.text) return write(c.text());
					open = null;
					picking = { label: part.label, pick: c.pick! };
				}
			})),
			...(part.said == null ? [] : [{ label: 'None', quiet: true, onpick: () => write(part.without()) }])
		];
	});

	function along(e: KeyboardEvent) {
		if (e.key !== 'ArrowLeft' && e.key !== 'ArrowRight') return;
		const all = [...row!.querySelectorAll<HTMLElement>('.chip')];
		const i = all.indexOf(e.target as HTMLElement);
		if (i < 0) return;
		e.preventDefault();
		all[(i + (e.key === 'ArrowRight' ? 1 : -1) + all.length) % all.length].focus();
	}

	/** The browser's own picker, open at once where it can be. */
	function pickNow(node: HTMLInputElement) {
		void tick().then(() => {
			node.focus();
			try {
				node.showPicker();
			} catch {
				// it is written, or opened from its button
			}
		});
	}

	function picked(value: string) {
		const p = picking!.pick;
		if (p.kind === 'date') {
			const day = parseIsoDate(value);
			if (day != null && day >= today - 366) write(p.put(day));
		} else {
			const time = parseIsoTime(value);
			if (time != null) write(p.put(time));
		}
	}
</script>

<div class="chips" bind:this={row} role="toolbar" tabindex="-1" aria-label="All a task can have" onkeydown={along}>
	{#each parts as p (p.label)}
		{#if picking?.label === p.label}
			{@const pick = picking.pick}
			<label class="picker">
				<Icon name={p.icon} size={16} />
				{#if pick.kind === 'date'}
					<input type="date" aria-label={`${p.label}: another day`} value={pick.value == null ? '' : isoDate(pick.value)} use:pickNow onchange={(e) => picked(e.currentTarget.value)} />
				{:else}
					<!-- an hour is whole once it is left, or with Enter: each figure typed is a change -->
					<input
						type="time"
						aria-label={`${p.label}: another hour`}
						value={isoTime(pick.value ?? 540)}
						use:pickNow
						onblur={(e) => picked(e.currentTarget.value)}
						onkeydown={(e) => {
							if (e.key !== 'Enter') return;
							e.preventDefault();
							picked(e.currentTarget.value);
						}}
					/>
				{/if}
			</label>
		{:else}
			<button
				type="button"
				class="chip"
				class:said={p.said != null}
				class:open={open?.label === p.label}
				style:--hue={MARK_HUES[p.mark]}
				tabindex={stop === p.label ? 0 : -1}
				aria-label={`${p.label}: ${p.said ?? 'none'}`}
				aria-haspopup="menu"
				aria-expanded={open?.label === p.label}
				onfocus={() => (stop = p.label)}
				onpointerdown={(e) => e.preventDefault()}
				onclick={(e) => toggle(p, e)}
			>
				<Icon name={p.icon} size={16} />{p.said ?? p.label}
			</button>
		{/if}
	{/each}
</div>
{#if open && part}
	{#key open.label}
		<SmallMenu anchor={open.anchor} label={part.label} {choices} keys={open.keys} {up} onclose={() => (open = null)} />
	{/key}
{/if}

<style>
	.chips {
		display: flex;
		flex-wrap: wrap;
		gap: 7px;
		outline: none;
	}
	.chip,
	.picker {
		height: 34px;
		padding: 0 13px 0 11px;
		border: 0;
		border-radius: 999px;
		background: var(--chip);
		color: var(--text);
		font-size: 14px;
		font-weight: 500;
		display: flex;
		align-items: center;
		gap: 7px;
		flex: none;
		white-space: nowrap;
	}
	.chip :global(.ico) {
		color: var(--muted);
	}
	.chip:hover {
		background: var(--neutral-container);
	}
	.said {
		background: color-mix(in srgb, var(--hue) 18%, transparent);
		color: color-mix(in srgb, var(--hue) 62%, var(--text));
		font-weight: 600;
	}
	.said:hover {
		background: color-mix(in srgb, var(--hue) 26%, transparent);
	}
	.said :global(.ico) {
		color: inherit;
	}
	.open {
		box-shadow: inset 0 0 0 2px currentColor;
	}
	.picker input {
		border: 0;
		background: none;
		outline: none;
		font-size: 14px;
	}
	@media (max-width: 860px) {
		.chips {
			flex-wrap: nowrap;
			overflow-x: auto;
			scrollbar-width: none;
			margin: 0 -20px;
			padding: 3px 20px;
			overscroll-behavior-x: contain;
		}
		.chip,
		.picker {
			height: 42px;
			padding: 0 16px 0 13px;
			font-size: 15px;
		}
	}
</style>
