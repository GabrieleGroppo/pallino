<script lang="ts" generics="L extends { key: string }">
	import { tick, untrack, type Snippet } from 'svelte';
	import { createVirtualizer } from '@tanstack/svelte-virtual';
	import { measureLater } from './measureLater';

	/** A long list, of which only the lines in sight are drawn. It scrolls by itself. */
	let {
		lines,
		size,
		row,
		empty,
		label,
		role,
		start = 0,
		onscroll,
		oncontextmenu
	}: {
		lines: L[];
		/** About how tall a line is, until it is drawn and measured. */
		size: (l: L) => number;
		row: Snippet<[L]>;
		/** In place of the lines, when there are none. */
		empty: Snippet;
		label: string;
		role: 'listbox' | 'list';
		/** Where it starts scrolled to. */
		start?: number;
		onscroll?: (top: number) => void;
		oncontextmenu?: (e: MouseEvent) => void;
	} = $props();

	let scroller = $state<HTMLDivElement | null>(null);
	const virtualizer = createVirtualizer<HTMLDivElement, HTMLDivElement>({
		count: 0,
		getScrollElement: () => scroller,
		estimateSize: () => 46,
		overscan: 10,
		initialOffset: untrack(() => start)
	});
	$effect(() => {
		const [all, of] = [lines, size];
		// asked for every row below one just measured: worked out once per list
		const keys = all.map((l) => l.key);
		const sizes = Float64Array.from(all, of);
		// setOptions updates the virtualizer's store: read without tracking it, or this effect would run again forever
		untrack(() => $virtualizer.setOptions({ count: all.length, getItemKey: (i) => keys[i] ?? i, estimateSize: (i) => sizes[i] ?? 46 }));
	});
	$effect(() => {
		const el = scroller;
		if (el && untrack(() => start) > 0) void tick().then(() => el.scrollTo(0, untrack(() => start)));
	});
	// measured together after each batch of rows, so the page is laid out once (measureLater)
	const measure = measureLater((node) => $virtualizer.measureElement(node as HTMLDivElement));

	/** Brings line [index] into sight. */
	export function show(index: number) {
		$virtualizer.scrollToIndex(index, { align: 'auto' });
	}

	export function toTop() {
		scroller?.scrollTo(0, 0);
	}
</script>

<!-- svelte-ignore a11y_no_static_element_interactions (the right click is the rows' own menu, also behind their ⋯) -->
<div class="scroller" bind:this={scroller} onscroll={(e) => onscroll?.(e.currentTarget.scrollTop)} {oncontextmenu} data-ready="true" data-page-scroll>
	{#if lines.length === 0}{@render empty()}{/if}
	<div class="sizer" {role} aria-label={label} tabindex="-1" style:height={`${$virtualizer.getTotalSize()}px`}>
		{#each $virtualizer.getVirtualItems() as item (item.key)}
			{@const l = lines[item.index]}
			{#if l}
				<div class="item" data-index={item.index} use:measure style:transform={`translateY(${item.start}px)`}>{@render row(l)}</div>
			{/if}
		{/each}
	</div>
</div>

<style>
	.scroller {
		flex: 1;
		min-height: 0;
		overflow-y: auto;
		/* read in one look: as long as it can be, in the middle of the page */
		padding: 4px max(var(--workspace-gutter), calc((100% - var(--workspace-content)) / 2)) 48px;
		outline: none;
		scrollbar-width: thin;
	}
	.sizer {
		position: relative;
		outline: none;
	}
	.item {
		position: absolute;
		top: 0;
		left: 0;
		width: 100%;
	}
	.item :global(h2) {
		margin: 0;
		padding: 18px 10px 6px;
		font-size: 17px;
		line-height: 28px;
		font-weight: 700;
		display: flex;
		align-items: baseline;
		gap: 9px;
	}
	.item :global(h2 small),
	.item :global(h2 span) {
		font-size: 13.5px;
		font-weight: 500;
		color: var(--muted);
	}
	.item :global(h2 span) {
		margin-left: auto;
		font-variant-numeric: tabular-nums;
	}
	@media (max-width: 860px) {
		.scroller {
			/* the + is over the end of it */
			padding-bottom: 96px;
			scrollbar-width: none;
		}
		.item :global(h2) {
			padding-top: 14px;
			font-size: 18px;
		}
	}
</style>
