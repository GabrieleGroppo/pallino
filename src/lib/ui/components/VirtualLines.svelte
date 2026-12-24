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
		/** How tall a line is, or about, until it is drawn and measured: the nearer, the less there is to put right. */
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

	/** The lines drawn above and under those in sight, for the scroll to find them there. */
	const AROUND = 10;
	const FEW_AROUND = 1;

	let scroller = $state<HTMLDivElement | null>(null);
	/** The lines the virtualizer has: they change together, or its rows would be drawn twice, the first time with others' lines. */
	let drawn = $state.raw<L[]>([]);
	const virtualizer = createVirtualizer<HTMLDivElement, HTMLDivElement>({
		count: 0,
		getScrollElement: () => scroller,
		estimateSize: () => 45,
		overscan: FEW_AROUND,
		initialOffset: untrack(() => start)
	});
	$effect(() => {
		const [all, of] = [lines, size];
		// asked for every row below one just measured: worked out once per list
		const sizes = new Float64Array(all.length);
		for (let i = 0; i < all.length; i++) sizes[i] = of(all[i]);
		// setOptions updates the virtualizer's store: read without tracking it, or this effect would run again forever
		untrack(() => {
			// another list: what is in sight first, the rows around it once that is painted
			const overscan = sameHere(all) ? AROUND : FEW_AROUND;
			drawn = all;
			$virtualizer.setOptions({ count: all.length, getItemKey: (i) => all[i]?.key ?? i, estimateSize: (i) => sizes[i] ?? 45, overscan });
		});
		const later = afterPaint(() => $virtualizer.options.overscan !== AROUND && $virtualizer.setOptions({ overscan: AROUND }));
		return later;
	});

	/** Whether [all] has, about where they are, most of the lines drawn now. */
	function sameHere(all: L[]): boolean {
		const items = $virtualizer.getVirtualItems();
		if (items.length === 0) return false;
		const near = new Set(all.slice(Math.max(0, items[0].index - AROUND), items[items.length - 1].index + AROUND).map((l) => l.key));
		return items.filter((i) => near.has(String(i.key))).length * 2 > items.length;
	}

	/** Does [what] after the next frame is painted; what it returns gives it up. */
	function afterPaint(what: () => void): () => void {
		let timer: ReturnType<typeof setTimeout> | undefined;
		const frame = requestAnimationFrame(() => (timer = setTimeout(what)));
		return () => {
			cancelAnimationFrame(frame);
			clearTimeout(timer);
		};
	}
	$effect(() => {
		const el = scroller;
		if (el && untrack(() => start) > 0) void tick().then(() => el.scrollTo(0, untrack(() => start)));
	});
	// measured together, before they are painted (measureLater)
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
			{@const l = drawn[item.index]}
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
