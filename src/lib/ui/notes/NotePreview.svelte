<script lang="ts">
	import { tick, untrack, type Snippet } from 'svelte';
	import { createVirtualizer } from '@tanstack/svelte-virtual';
	import { measureLater } from '$lib/ui/components/measureLater';
	import { drawBlock, referencesOf, type DrawnBlock, type ParsedBlock, type ParsedNote } from '$lib/logic/notes/preview';
	import { diagramFits, isDiagram } from '$lib/logic/notes/diagrams';
	import type { Seg } from '$lib/logic/notes/markdownInline';
	import Inline from './Inline.svelte';
	import MarkdownBlock from './MarkdownBlock.svelte';
	import { readNote } from './markdownClient';

	/**
	 * A note's text as it reads, and the box it scrolls in. Nodes are built from its blocks, never HTML from the text.
	 * A long note opens on its start, read at once, while the markdown worker reads the rest; then only the blocks in
	 * view are drawn (what the task list does with its tasks), so 150 KB opens, scrolls and ticks like a short note.
	 */
	let {
		body,
		skipLine = null,
		ontodo = undefined,
		ontag = undefined,
		start = 0,
		onplace = undefined,
		head = undefined
	}: {
		body: string;
		skipLine?: number | null;
		ontodo?: (line: number) => void;
		ontag?: (tag: string) => void;
		/** The line of the text (from 0) it opens on: where the note was left. */
		start?: number;
		/** The first and last lines in sight, as it scrolls. */
		onplace?: (top: number, bottom: number) => void;
		/** What is over the text and scrolls with it: the note's title. */
		head?: Snippet;
	} = $props();

	/** How tall the head is: where the text starts. */
	let above = $state(0);

	/** Up to this many blocks all of them are drawn (finding in the page works); beyond, the ones in view. */
	const VIRTUAL_FROM = 150;

	let note = $state.raw<ParsedNote>({ blocks: [], links: [], footnotes: [] });
	let reading = $state(false);
	/** A text long enough for the worker: drawn as a virtual list from its first screen. */
	let long = $state(false);
	let folded = $state<Record<number, boolean>>({});
	let generation = 0;

	$effect(() => {
		const text = body;
		const mine = ++generation;
		const r = readNote(text);
		// a changed text (a to-do ticked) keeps what is drawn until the worker has read it again
		untrack(() => {
			reading = r.later != null;
			long = r.later != null;
			if (!r.later) note = r.now;
			// a long note's first screen comes in the task after the page's frame: two short tasks, not a long one
			else if (note.blocks.length === 0)
				setTimeout(() => {
					if (mine === generation && note.blocks.length === 0) note = r.now;
				}, 0);
		});
		r.later
			?.then(async (full) => {
				// receiving thousands of blocks is a task; drawing them is the next one, so neither blocks the page long
				await new Promise((resolve) => setTimeout(resolve, 0));
				if (mine !== generation) return;
				note = full;
				reading = false;
			})
			.catch(() => (reading = false));
	});

	const refs = $derived(referencesOf(note));
	const blocks = $derived(skipLine == null ? note.blocks : note.blocks.filter((b) => b.line !== skipLine));

	/**
	 * What the list draws: the blocks, and a paragraph of thousands of pieces (a line of 50 KB, 8,000 bold words) in
	 * parts of a few hundred, each drawn only when in view. A part ends at a space, so the text reads on.
	 */
	/** A part of a long paragraph: its pieces; [more] when another part follows it. Other items are the blocks. */
	interface Part {
		part: true;
		key: string;
		block: ParsedBlock;
		segs: Seg[];
		more: boolean;
	}
	type Item = ParsedBlock | Part;
	const isPart = (it: Item): it is Part => 'part' in it;
	const keyOf = (it: Item) => (isPart(it) ? it.key : it.line);
	const blockOf = (it: Item) => (isPart(it) ? it.block : it);
	const PART_SEGS = 60;
	const PART_CHARS = 1000;

	function parts(d: DrawnBlock): Seg[][] {
		const out: Seg[][] = [];
		let cur: Seg[] = [];
		let chars = 0;
		const flush = () => {
			if (cur.length > 0) out.push(cur);
			cur = [];
			chars = 0;
		};
		for (const seg of d.segs) {
			let text = seg.text;
			// a piece of plain text longer than a part goes in several, cut at a space when there is one
			while (text.length > PART_CHARS) {
				let cut = text.lastIndexOf(' ', PART_CHARS);
				if (cut < PART_CHARS / 2) cut = PART_CHARS;
				cur.push({ ...seg, text: text.slice(0, cut) });
				flush();
				text = text.slice(cut);
			}
			cur.push(text === seg.text ? seg : { ...seg, text });
			chars += text.length;
			if (cur.length >= PART_SEGS || chars >= PART_CHARS) flush();
		}
		flush();
		return out;
	}

	const tooLong = (b: ParsedBlock) => b.kind === 'Paragraph' && b.drawn != null && (b.drawn.segs.length > PART_SEGS || b.text.length > PART_CHARS);
	const items = $derived.by<Item[]>(() => {
		// most notes have no such paragraph: the blocks are the items, with nothing made for them
		if (!blocks.some(tooLong)) return blocks;
		const out: Item[] = [];
		for (const b of blocks) {
			if (tooLong(b)) {
				const ps = parts(b.drawn!);
				ps.forEach((segs, i) => out.push({ part: true, key: `${b.line}:${i}`, block: b, segs, more: i < ps.length - 1 }));
			} else out.push(b);
		}
		return out;
	});
	const virtual = $derived(long || items.length > VIRTUAL_FROM || items.length > blocks.length);

	// while nothing else happens, the blocks' pieces are read ahead, so scrolling only builds nodes
	$effect(() => {
		const list = blocks;
		const r = refs;
		let i = 0;
		let handle = 0;
		const idle = (globalThis.requestIdleCallback ?? ((f: IdleRequestCallback) => setTimeout(() => f({ didTimeout: false, timeRemaining: () => 8 }), 50))) as typeof requestIdleCallback;
		const cancel = (globalThis.cancelIdleCallback ?? clearTimeout) as typeof cancelIdleCallback;
		const work = (deadline: IdleDeadline) => {
			// a few milliseconds at a time: the browser's idle time can be 50 ms, a long task of its own
			const until = performance.now() + 8;
			while (i < list.length && deadline.timeRemaining() > 1 && performance.now() < until) drawBlock(list[i++], r);
			if (i < list.length) handle = idle(work);
		};
		if (list.length > VIRTUAL_FROM) handle = idle(work);
		return () => cancel(handle);
	});

	function isFolded(b: ParsedBlock): boolean {
		return folded[b.line] ?? b.callout?.fold === '-';
	}

	// ---- only the blocks in view, for a long note ----
	let scrollEl = $state<HTMLDivElement | null>(null);
	const virtualizer = createVirtualizer<HTMLDivElement, HTMLDivElement>({
		count: 0,
		getScrollElement: () => scrollEl,
		estimateSize: () => 44,
		// blocks can be tall (a table, a code block): a few beyond the screen are enough
		overscan: 5
	});

	/** A first guess of a block's height, before it is measured: by its kind and how much text it has. */
	function lines(text: string): number {
		let n = 1;
		for (let i = text.indexOf('\n'); i >= 0; i = text.indexOf('\n', i + 1)) n++;
		return n;
	}

	function estimate(item: Item | undefined): number {
		if (!item) return 44;
		if (isPart(item)) return Math.ceil(item.segs.reduce((n, x) => n + x.text.length, 0) / 64) * 29 + (item.more ? 0 : 16);
		const b = item;
		const line = 29;
		// the space between blocks is the phone's, 6 px, plus the room above a heading
		const gap = 8;
		switch (b.kind) {
			case 'H1':
				return 46 + gap;
			case 'H2':
				return 38 + gap;
			case 'H3':
				return line + gap;
			case 'Rule':
				return 12 + gap;
			case 'Code':
				if (isDiagram(b) && diagramFits(b.text)) return 320 + gap;
			// falls through (code as it is written)
			case 'Math':
				return (lines(b.text) + 1) * 21 + gap;
			case 'Table':
				return ((b.table?.rows.length ?? 0) + 1) * 34 + gap;
			case 'Image':
				return 360 + gap;
			case 'Quote':
				return lines(b.text) * line + (b.callout ? 30 : 0) + gap;
			default:
				return Math.max(1, Math.ceil(b.text.length / 64)) * line + gap;
		}
	}

	$effect(() => {
		const list = items;
		const on = virtual;
		// the virtualizer asks for the key and the guessed height of every row below one just measured, at each
		// scroll: worked out once per text, they are a look-up
		const keys = on ? list.map(keyOf) : [];
		const sizes = on ? Float64Array.from(list, estimate) : new Float64Array(0);
		const scrollMargin = above;
		// setOptions updates the virtualizer's store: untracked, or this effect would run again forever
		untrack(() =>
			$virtualizer.setOptions({
				count: on ? list.length : 0,
				getItemKey: (i) => keys[i] ?? i,
				estimateSize: (i) => sizes[i] ?? 44,
				scrollMargin
			})
		);
	});

	// measured together after each batch of rows, so the page is laid out once (measureLater)
	const measure = measureLater((node) => $virtualizer.measureElement(node as HTMLDivElement));

	// ---- where the text is: the lines in sight, the line it opens on, a line to go to ----

	/** The last of the [lines] (in order) that isn't after [line], or the first. */
	function lastUpTo(count: number, lineOf: (i: number) => number, line: number): number {
		let lo = 0;
		let hi = count - 1;
		while (lo < hi) {
			const mid = (lo + hi + 1) >> 1;
			if (lineOf(mid) <= line) lo = mid;
			else hi = mid - 1;
		}
		return lo;
	}

	const drawn = () => [...(scrollEl?.querySelectorAll<HTMLElement>(':scope > .flow > .block') ?? [])];

	/** Puts the block of [line] at the top; [smooth] shows the way there. */
	export function goTo(line: number, smooth = true) {
		const el = scrollEl;
		if (!el) return;
		const behavior = smooth ? 'smooth' : 'instant';
		// the start of the text is the top of the page, whatever the first block
		if (blocks.length === 0 || line <= blocks[0].line) el.scrollTo({ top: 0, behavior });
		else if (virtual) {
			const i = lastUpTo(items.length, (k) => blockOf(items[k]).line, line);
			// far away, the rows between aren't measured: the way there can't be shown
			$virtualizer.scrollToIndex(i, { align: 'start', behavior: 'auto' });
		} else {
			const rows = drawn();
			const row = rows[lastUpTo(rows.length, (k) => Number(rows[k].dataset.line), line)];
			if (row) el.scrollTo({ top: above + row.offsetTop, behavior });
		}
	}

	function tellPlace() {
		const el = scrollEl;
		if (!el || !onplace || waiting || blocks.length === 0) return;
		const from = el.scrollTop + 4;
		const to = el.scrollTop + el.clientHeight - 4;
		// with the head in sight, the text is at its start
		const start = el.scrollTop <= Math.max(4, above - 24);
		if (virtual) {
			const rows = $virtualizer.getVirtualItems();
			const top = rows.find((r) => r.end > from) ?? rows[0];
			const bottom = rows.findLast((r) => r.start < to) ?? top;
			if (top) onplace(start ? 0 : blockOf(items[top.index]).line, blockOf(items[bottom.index]).line);
		} else {
			const rows = drawn();
			const top = rows.find((r) => above + r.offsetTop + r.offsetHeight > from) ?? rows[0];
			const bottom = rows.findLast((r) => above + r.offsetTop < to) ?? top;
			if (top) onplace(start ? 0 : Number(top.dataset.line), Number(bottom.dataset.line));
		}
	}
	let telling = 0;
	function onscroll() {
		if (telling) return;
		telling = requestAnimationFrame(() => {
			telling = 0;
			tellPlace();
		});
	}

	/** Until the text is read as far as the line it opens on, its start isn't shown: it would jump from there. */
	// svelte-ignore state_referenced_locally (where it opens; a preview is made again for another note)
	let waiting = $state(start > 0);
	$effect(() => {
		if (blocks.length === 0) return;
		const read = !reading || blocks[blocks.length - 1].line >= start + 40;
		if (!read) return;
		untrack(() => {
			if (!waiting) {
				// the lines in sight, once they are drawn (and again as the text changes)
				void tick().then(onscroll);
				return;
			}
			void tick().then(() => {
				goTo(start, false);
				// a virtual list measures the rows it lands on, and settles in the next frames
				requestAnimationFrame(() => {
					goTo(start, false);
					waiting = false;
					onscroll();
				});
			});
		});
	});
	// whatever happens to the reading, the text shows
	$effect(() => {
		const timer = setTimeout(() => (waiting = false), 1200);
		return () => clearTimeout(timer);
	});
</script>

<div class="preview" class:waiting bind:this={scrollEl} {onscroll} aria-busy={reading} data-blocks={blocks.length}>
	{#if head}<div class="head" bind:offsetHeight={above}>{@render head()}</div>{/if}
	{#if virtual}
		<div class="sizer" style:height={`${$virtualizer.getTotalSize()}px`}>
			{#each $virtualizer.getVirtualItems() as row (row.key)}
				{@const it = items[row.index]}
				{#if it}
					{@const b = blockOf(it)}
					<div class="item" class:more={isPart(it) && it.more} data-index={row.index} use:measure style:transform={`translateY(${row.start - above}px)`}>
						{#if isPart(it)}
							<p class="part"><Inline segs={it.segs} {ontag} /></p>
						{:else}
							<MarkdownBlock block={drawBlock(b, refs)} folded={isFolded(b)} onfold={() => (folded = { ...folded, [b.line]: !isFolded(b) })} {ontodo} {ontag} />
						{/if}
					</div>
				{/if}
			{/each}
		</div>
	{:else}
		<div class="flow">
			{#if !reading && blocks.length === 0}<p class="nothing">Nothing to preview yet.</p>{/if}
			{#each blocks as b (b.line)}
				<div class="block" data-line={b.line}>
					<MarkdownBlock block={drawBlock(b, refs)} folded={isFolded(b)} onfold={() => (folded = { ...folded, [b.line]: !isFolded(b) })} {ontodo} {ontag} />
				</div>
			{/each}
		</div>
	{/if}
</div>

<style>
	.preview {
		flex: 1;
		min-height: 0;
		overflow-y: auto;
		/* the end of the text comes up from under what floats over it */
		padding-bottom: var(--foot, 24px);
		/* in a note's pane, room beside the text that is its own: its bar at the pane's edge (NotePane) */
		padding-inline: var(--pad-left, var(--page-pad, 0)) var(--pad-right, var(--page-pad, 0));
		font-size: var(--md-size, 19px);
		font-family: var(--note-font);
		line-height: 1.5;
		overflow-wrap: anywhere;
		scrollbar-width: thin;
		scrollbar-color: color-mix(in srgb, currentColor 35%, transparent) transparent;
		contain: strict;
		overscroll-behavior: contain;
	}
	/* opening where it was left: its start isn't shown on the way there */
	.waiting > * {
		visibility: hidden;
	}
	.flow {
		position: relative;
		display: flex;
		flex-direction: column;
		gap: var(--md-gap, 14px);
	}
	.sizer {
		position: relative;
		width: 100%;
	}
	.item {
		position: absolute;
		top: 0;
		left: 0;
		width: 100%;
		padding-bottom: var(--md-gap, 14px);
		contain: layout style;
	}
	/* the parts of one long paragraph follow each other without the space between blocks */
	.item.more {
		padding-bottom: 0;
	}
	.part {
		margin: 0;
	}
	.nothing {
		margin: 0;
		opacity: 0.7;
	}
</style>
