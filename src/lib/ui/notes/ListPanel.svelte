<script lang="ts">
	import { inlinePlainText, inlineSegments } from '$lib/logic/notes/markdownInline';
	import { allUnticked, allWordsOf, doneLastOrder, isDone, isDoneLast, isTodo, listMove, numberOf, reordered, ticked, type NoteList, type NoteListItem } from '$lib/logic/notes/noteLists';
	import Icon from '$lib/ui/components/Icon.svelte';
	import Inline from './Inline.svelte';
	import { tick } from 'svelte';

	/**
	 * The panel of a list of a note (ui/notes/ListPanel.kt), coming down from the top of the note as a table's does
	 * (EmbedPanel): its items in a row each, to tick and to move by their handle with the items under them (↑ and ↓ on
	 * the handle too), and for its to-dos Uncheck all and Checked to the bottom, which keeps the ticked ones there from
	 * then on (the list's DONE_LAST line). Closing it (its tick, Esc, a click under it) gives the items as they are now,
	 * and whether they keep the ticked at the bottom ([ondone]). Loaded when a list is opened.
	 */
	let { list, ondone }: { list: NoteList; ondone: (items: NoteListItem[], doneLast: boolean) => void } = $props();

	interface Row {
		id: number;
		item: NoteListItem;
	}
	// svelte-ignore state_referenced_locally (a panel is made for one list: see {#key} where it is used)
	let rows = $state<Row[]>(list.items.map((item, id) => ({ id, item })));
	const todos = $derived(rows.filter((r) => isTodo(r.item)).length);
	const done = $derived(rows.filter((r) => isDone(r.item)).length);

	/** The ticked items go to the bottom by themselves. */
	// svelte-ignore state_referenced_locally (a panel is made for one list)
	let doneLast = $state(isDoneLast(list));

	const items = () => rows.map((r) => r.item);
	function finish() {
		ondone(items(), doneLast);
	}

	function toggle(r: Row) {
		if (!isTodo(r.item)) return;
		r.item = ticked(r.item, !isDone(r.item));
		if (doneLast) sinkDone();
	}

	function keepDoneLast(on: boolean) {
		doneLast = on;
		if (on) sinkDone();
	}

	/** The ticked items at the bottom, the rows keeping their ids. */
	function sinkDone() {
		const order = doneLastOrder(items());
		if (order.every((k, i) => k === i)) return;
		const sorted = reordered(items(), order);
		const moved = order.map((k) => rows[k]);
		moved.forEach((r, i) => (r.item = sorted[i]));
		rows = moved;
	}
	function untickAll() {
		allUnticked(items()).forEach((it, i) => (rows[i].item = it));
	}

	/** One step up or down for the row at [index], with the items under it; the rows it went past, or null. */
	function step(index: number, down: boolean): Row[] | null {
		const m = listMove(
			rows.map((r) => r.item.depth),
			index,
			down
		);
		if (!m) return null;
		const passed = rows.slice(m.passed.first, m.passed.last + 1);
		const numbered = reordered(items(), m.order);
		const order = m.order.map((i) => rows[i]);
		order.forEach((r, i) => (r.item = numbered[i]));
		rows = order;
		return passed;
	}

	/** ↑ and ↓ on a handle: the item a step that way, the handle keeping the focus. */
	function onHandleKey(e: KeyboardEvent, r: Row) {
		if (e.key !== 'ArrowUp' && e.key !== 'ArrowDown') return;
		e.preventDefault();
		if (!step(rows.indexOf(r), e.key === 'ArrowDown')) return;
		void tick().then(() => el?.querySelector<HTMLButtonElement>(`button[data-handle="${r.id}"]`)?.focus());
	}

	// ---- an item dragged by its handle, with the ones under it ----
	/** The rows moving, and how far from their place they are drawn. */
	let dragged = $state<Set<number>>(new Set());
	let offset = $state(0);
	let draggedId = -1;
	let lastY = 0;
	const heights = new Map<number, number>();

	function block(index: number): Row[] {
		const depth = rows[index].item.depth;
		const out = [rows[index]];
		for (let i = index + 1; i < rows.length && rows[i].item.depth > depth; i++) out.push(rows[i]);
		return out;
	}

	function startDrag(e: PointerEvent, r: Row) {
		if (e.button !== 0) return;
		e.preventDefault();
		(e.currentTarget as HTMLElement).setPointerCapture(e.pointerId);
		for (const row of el?.querySelectorAll<HTMLElement>('[data-row]') ?? []) heights.set(Number(row.dataset.row), row.offsetHeight);
		draggedId = r.id;
		dragged = new Set(block(rows.indexOf(r)).map((x) => x.id));
		offset = 0;
		lastY = e.clientY;
	}

	/** The dragged rows follow the pointer; past half of what is beside them, they take its place. */
	function drag(e: PointerEvent) {
		if (draggedId < 0) return;
		offset += e.clientY - lastY;
		lastY = e.clientY;
		for (;;) {
			const i = rows.findIndex((r) => r.id === draggedId);
			const down = offset > 0;
			const m = listMove(
				rows.map((r) => r.item.depth),
				i,
				down
			);
			if (!m) return;
			let h = 0;
			for (let k = m.passed.first; k <= m.passed.last; k++) h += heights.get(rows[k].id) ?? 0;
			if (h === 0 || Math.abs(offset) < h / 2) return;
			step(i, down);
			offset += down ? -h : h;
		}
	}

	function endDrag() {
		draggedId = -1;
		dragged = new Set();
		offset = 0;
	}

	const DOTS = ['•', '◦', '▪'];

	let el = $state<HTMLDialogElement>();
	$effect(() => {
		if (el && !el.open) el.showModal();
	});
</script>

<!-- a click under the panel closes it, keeping what was done -->
<dialog
	bind:this={el}
	class="panel"
	aria-label="List"
	oncancel={(e) => {
		e.preventDefault();
		finish();
	}}
	onclick={(e) => {
		if (e.target === el) finish();
	}}
>
	<div class="sheet">
		<div class="top">
			<Icon name={todos > 0 ? 'listCheck' : 'lists'} size={20} />
			<h2>List</h2>
			{#if todos > 0}<span class="count">{done}/{todos}</span>{/if}
			<span class="grow"></span>
			<button class="round strong" aria-label="Done" title="Done (Esc)" onclick={finish}><Icon name="check" size={18} /></button>
		</div>
		<div class="body" role="list">
			{#each rows as r (r.id)}
				{@const words = allWordsOf(r.item)}
				{@const n = numberOf(r.item)}
				{@const said = inlinePlainText(words).trim()}
				<div
					class="row"
					role="listitem"
					data-row={r.id}
					class:dragging={dragged.has(r.id)}
					style:padding-left={`${r.item.depth * 24}px`}
					style:transform={dragged.has(r.id) ? `translateY(${offset}px)` : null}
				>
					{#if isTodo(r.item)}
						<button class="mark" role="checkbox" aria-checked={isDone(r.item)} aria-label={said || 'To do'} onclick={() => toggle(r)}
							><span class="box" class:done={isDone(r.item)}>{#if isDone(r.item)}<Icon name="check" size={14} strokeWidth={3} />{/if}</span></button
						>
					{:else}
						<span class="mark" aria-hidden="true">{n != null ? `${n}.` : DOTS[r.item.depth % DOTS.length]}</span>
					{/if}
					<span class="words" class:done={isDone(r.item)}><Inline segs={inlineSegments(words)} /></span>
					<button
						class="handle"
						data-handle={r.id}
						aria-label={`Move ${said}`}
						title="Drag to move (↑ ↓)"
						onpointerdown={(e) => startDrag(e, r)}
						onpointermove={drag}
						onpointerup={endDrag}
						onpointercancel={endDrag}
						onkeydown={(e) => onHandleKey(e, r)}><Icon name="grip" size={18} /></button
					>
				</div>
			{/each}
		</div>
		{#if todos > 0}
			<div class="foot">
				<button class="pill" disabled={done === 0} onclick={untickAll}><Icon name="checkbox" size={16} />Uncheck all</button>
				<!-- the ticked at the bottom, from now on: as a shopping list -->
				<button class="pill" class:on={doneLast} role="switch" aria-checked={doneLast} onclick={() => keepDoneLast(!doneLast)}
					><Icon name="arrowDown" size={16} />Checked to the bottom</button
				>
			</div>
		{/if}
	</div>
</dialog>

<style>
	.panel {
		margin: 0 auto auto;
		padding: 0;
		border: 0;
		width: min(760px, 100vw);
		max-width: 100vw;
		max-height: calc(100dvh - 16px);
		background: transparent;
		color: var(--text);
		overflow: visible;
		animation: down 0.22s ease-out;
	}
	.panel::backdrop {
		background: rgba(0, 0, 0, 0.28);
	}
	@keyframes down {
		from {
			transform: translateY(-40px);
			opacity: 0;
		}
	}
	.sheet {
		width: 100%;
		box-sizing: border-box;
		background: var(--elevated);
		border-radius: 0 0 28px 28px;
		box-shadow: 0 12px 36px rgba(0, 0, 0, 0.3);
		padding: calc(10px + var(--safe-top, 0px)) 18px 18px;
		display: flex;
		flex-direction: column;
		max-height: calc(100dvh - 16px);
	}
	.top {
		display: flex;
		align-items: center;
		gap: 8px;
		padding-bottom: 10px;
	}
	h2 {
		margin: 0;
		font-size: 17px;
		font-weight: 600;
	}
	.count {
		font-size: 15px;
		opacity: 0.7;
		font-variant-numeric: tabular-nums;
	}
	.grow {
		flex: 1;
	}
	.round {
		width: 40px;
		height: 40px;
		border-radius: 50%;
		border: 1px solid color-mix(in srgb, var(--text) 24%, transparent);
		background: var(--neutral-container);
		color: var(--text);
		display: grid;
		place-items: center;
		cursor: pointer;
	}
	/* Done: the accent with its own colour on it (in the dark the accent is light, and white on it can't be seen) */
	.round.strong {
		border-color: transparent;
		background: var(--accent, var(--main));
		color: var(--on-accent, #fff);
	}
	.round.strong:hover {
		background: color-mix(in srgb, var(--accent, var(--main)) 85%, var(--on-accent, #fff));
	}
	.body {
		min-height: 0;
		overflow: auto;
		display: flex;
		flex-direction: column;
	}
	.row {
		display: flex;
		align-items: center;
		border-radius: 12px;
		box-sizing: border-box;
		position: relative;
	}
	.row.dragging {
		z-index: 1;
		background: var(--neutral-container);
		box-shadow: 0 4px 14px rgba(0, 0, 0, 0.18);
	}
	.mark {
		flex: none;
		width: 36px;
		height: 36px;
		display: grid;
		place-items: center;
		border: 0;
		border-radius: 8px;
		background: none;
		color: var(--text);
		font: inherit;
		font-size: 15px;
		font-weight: 500;
		padding: 0;
	}
	button.mark {
		cursor: pointer;
	}
	button.mark:hover {
		background: color-mix(in srgb, var(--text) 8%, transparent);
	}
	.box {
		width: 20px;
		height: 20px;
		box-sizing: border-box;
		border: 2px solid currentColor;
		border-radius: 6px;
		display: grid;
		place-items: center;
	}
	.box.done {
		background: var(--text);
		color: var(--elevated);
	}
	.words {
		flex: 1;
		min-width: 0;
		padding: 8px 0 8px 8px;
		font-size: 16px;
		line-height: 22px;
		display: -webkit-box;
		-webkit-line-clamp: 2;
		line-clamp: 2;
		-webkit-box-orient: vertical;
		overflow: hidden;
		overflow-wrap: anywhere;
	}
	.words.done {
		text-decoration: line-through;
		opacity: 0.8;
	}
	.handle {
		flex: none;
		width: 44px;
		height: 44px;
		display: grid;
		place-items: center;
		border: 0;
		border-radius: 10px;
		background: none;
		color: var(--text);
		opacity: 0.6;
		cursor: grab;
		touch-action: none;
	}
	.handle:hover,
	.handle:focus-visible {
		opacity: 1;
		background: color-mix(in srgb, var(--text) 8%, transparent);
	}
	.row.dragging .handle {
		cursor: grabbing;
	}
	.foot {
		padding-top: 10px;
		display: flex;
		flex-wrap: wrap;
		gap: 8px;
	}
	.pill.on {
		border-color: transparent;
		background: var(--accent, var(--main));
		color: var(--on-accent, #fff);
	}
	.pill.on:hover {
		background: color-mix(in srgb, var(--accent, var(--main)) 85%, var(--on-accent, #fff));
	}
	.pill {
		display: inline-flex;
		align-items: center;
		gap: 6px;
		height: 40px;
		padding: 0 14px;
		border-radius: 20px;
		border: 1px solid color-mix(in srgb, var(--text) 24%, transparent);
		background: var(--neutral-container);
		color: var(--text);
		font: inherit;
		font-size: 14px;
		cursor: pointer;
	}
	.pill:hover:not(:disabled) {
		background: color-mix(in srgb, var(--neutral-container) 82%, var(--text));
	}
	.pill:disabled {
		opacity: 0.4;
		cursor: default;
	}
</style>
