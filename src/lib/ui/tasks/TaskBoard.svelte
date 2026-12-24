<script lang="ts">
	import type { TaskId } from '$lib/data/ids';
	import type { Task } from '$lib/data/tasks/Task';
	import type { Pool, PoolPlace } from '$lib/logic/pool/Pool';
	import type { LocalDate, LocalDateTime } from '$lib/logic/time';
	import Icon from '$lib/ui/components/Icon.svelte';
	import TaskCard from './TaskCard.svelte';
	import type { BoardColumn, BoardGroup } from './taskBoard';

	/**
	 * The tasks as a board: a column for each status, day, priority, project or person ([group]), side by side, each
	 * scrolling down, and the board sideways when they don't all fit. A card dragged with the mouse to another column is
	 * changed to be of it ([onmove]); the columns that can't take it go faint meanwhile. The keyboard and a card's menu
	 * (TasksScreen) do the same.
	 */
	let {
		columns,
		group,
		pool,
		place,
		selectedId,
		armed,
		today,
		now,
		onopen,
		ontoggle,
		onmove,
		onadd,
		onmenu,
		oncontextmenu
	}: {
		columns: BoardColumn[];
		group: BoardGroup;
		pool: Pool;
		place: PoolPlace;
		selectedId: TaskId | null;
		armed: TaskId | null;
		today: LocalDate;
		now: LocalDateTime;
		onopen: (t: Task) => void;
		ontoggle: (t: Task) => void;
		onmove: (t: Task, column: BoardColumn) => void;
		/** A new task that starts from what its column is. */
		onadd: (words: string) => void;
		onmenu: (el: HTMLElement, id: TaskId) => void;
		oncontextmenu: (e: MouseEvent) => void;
	} = $props();

	/**
	 * How many cards a column draws at first (as many as fill it), and how many more as it is scrolled near its end: a
	 * board of 10,000 tasks draws a few dozen cards, as the list draws only the rows seen.
	 */
	const FIRST = 6;
	const STEP = 12;
	let limits = $state<Record<string, number>>({});
	const limitOf = (c: BoardColumn) => limits[`${group}:${c.key}`] ?? FIRST;

	function grow(c: BoardColumn) {
		limits = { ...limits, [`${group}:${c.key}`]: limitOf(c) + STEP };
	}

	/** Columns growing together (the board just drawn): one a frame, so that no frame draws them all. */
	const growing: (() => void)[] = [];
	function oneAFrame(f: () => void) {
		growing.push(f);
		if (growing.length === 1) requestAnimationFrame(next);
	}
	function next() {
		growing.shift()?.();
		if (growing.length > 0) requestAnimationFrame(next);
	}

	/**
	 * The button of more cards, at the end of a column: drawn into sight (with some room, as the column is scrolled), it
	 * draws them itself. Asked again with each new [count], while it is still in sight.
	 */
	function nearEnd(node: HTMLElement, count: number) {
		void count;
		const io = new IntersectionObserver((entries) => entries.some((e) => e.isIntersecting) && oneAFrame(() => node.isConnected && node.click()), {
			root: node.closest('.cards'),
			rootMargin: '0px 0px 240px 0px'
		});
		io.observe(node);
		return {
			update() {
				io.unobserve(node);
				io.observe(node);
			},
			destroy: () => io.disconnect()
		};
	}

	let dragging = $state.raw<Task | null>(null);
	let over = $state<string | null>(null);
	let boardEl = $state<HTMLElement>();
	/** Where the card dragged can go: asked once, not at each move of the pointer. */
	const open = $derived(new Set(dragging ? columns.filter((c) => c.put(dragging!) != null).map((c) => c.key) : []));

	function start(t: Task, e: DragEvent) {
		if (!e.dataTransfer) return;
		e.dataTransfer.effectAllowed = 'move';
		// Firefox drags only with something in it
		e.dataTransfer.setData('text/plain', t.title);
		dragging = t;
	}

	function end() {
		dragging = null;
		over = null;
	}

	function dragover(c: BoardColumn, e: DragEvent) {
		if (!dragging) return;
		edgeScroll(e);
		if (!open.has(c.key)) {
			over = null;
			return;
		}
		e.preventDefault();
		if (e.dataTransfer) e.dataTransfer.dropEffect = 'move';
		over = c.key;
	}

	function drop(c: BoardColumn, e: DragEvent) {
		e.preventDefault();
		const t = dragging;
		const can = open.has(c.key);
		end();
		if (t && can) onmove(t, c);
	}

	/** Near the board's sides, while a card is dragged, the board goes that way. */
	function edgeScroll(e: DragEvent) {
		const el = boardEl;
		if (!el) return;
		const r = el.getBoundingClientRect();
		const EDGE = 64;
		if (e.clientX < r.left + EDGE) el.scrollLeft -= 14;
		else if (e.clientX > r.right - EDGE) el.scrollLeft += 14;
	}

	// the card chosen (with the keyboard, too) comes into sight
	$effect(() => {
		const id = selectedId;
		if (!id || !boardEl) return;
		boardEl.querySelector<HTMLElement>(`[data-task="${CSS.escape(id)}"]`)?.scrollIntoView({ block: 'nearest', inline: 'nearest' });
	});
</script>

<!-- svelte-ignore a11y_no_static_element_interactions (the right click is the cards' own menu, also behind their ⋯) -->
<div
	class="board"
	bind:this={boardEl}
	data-ready="true"
	{oncontextmenu}
	ondragleave={(e) => {
		if (!boardEl?.contains(e.relatedTarget as Node | null)) over = null;
	}}
>
	{#each columns as c (c.key)}
		{@const shown = c.tasks.slice(0, limitOf(c))}
		<section
			class="column"
			class:over={over === c.key}
			class:closed={dragging != null && !open.has(c.key) && !c.tasks.some((t) => t.id === dragging!.id)}
			aria-label={c.label}
			data-column={c.key}
			ondragover={(e) => dragover(c, e)}
			ondrop={(e) => drop(c, e)}
		>
			<header>
				<h2 class:late={c.key === 'overdue'}>{c.label}</h2>
				{#if c.sub}<span class="sub">{c.sub}</span>{/if}
				<span class="n" aria-label={`${c.tasks.length} tasks`}>{c.tasks.length}</span>
				{#if c.write != null}
					<button aria-label={`New task: ${c.label}`} title={`New task: ${c.label}`} onclick={() => onadd(c.write!)}><Icon name="plus" size={17} /></button>
				{/if}
			</header>
			<div class="cards" role="listbox" aria-label={c.label} tabindex="-1">
				{#each shown as t (t.id)}
					{@const space = pool.space(t.space)}
					{#if space}
						<TaskCard
							task={t}
							{space}
							{group}
							{today}
							{now}
							name={place.tag == null ? pool.nameOf(t) : null}
							progress={pool.progressOf(t.id)}
							selected={t.id === selectedId}
							armed={t.id === armed}
							dragged={dragging?.id === t.id}
							onopen={() => onopen(t)}
							ontoggle={() => ontoggle(t)}
							onmenu={(el) => onmenu(el, t.id)}
							ondragstart={(e) => start(t, e)}
							ondragend={end}
						/>
					{/if}
				{/each}
				{#if c.tasks.length > shown.length}
					<button class="more" use:nearEnd={shown.length} onclick={() => grow(c)}>
						Show {Math.min(STEP, c.tasks.length - shown.length)} more <span>of {c.tasks.length - shown.length}</span>
					</button>
				{/if}
			</div>
		</section>
	{/each}
</div>

<style>
	.board {
		flex: 1;
		min-width: 0;
		min-height: 0;
		display: flex;
		gap: 12px;
		padding: 12px var(--workspace-gutter) 16px;
		overflow-x: auto;
		overflow-y: hidden;
		scrollbar-width: thin;
		outline: none;
	}
	/*
	 * They start from the middle and go out on both sides, past the header's width; then they get narrower, down to
	 * what a card can be read in, and the board scrolls. (Margins, as what is centred with justify-content can't be
	 * scrolled to at its start.)
	 */
	.column:first-child {
		margin-left: auto;
	}
	.column:last-child {
		margin-right: auto;
	}
	.column {
		flex: 0 1 340px;
		min-width: 224px;
		min-height: 0;
		display: flex;
		flex-direction: column;
		border-radius: 18px;
		background: var(--backdrop);
	}
	.column.over {
		box-shadow: inset 0 0 0 2px var(--accent);
	}
	.column.closed {
		opacity: 0.45;
	}
	header {
		display: flex;
		align-items: center;
		gap: 7px;
		min-height: 46px;
		padding: 4px 8px 0 16px;
		min-width: 0;
	}
	h2 {
		margin: 0;
		font-size: 14.5px;
		font-weight: 700;
		white-space: nowrap;
		overflow: hidden;
		text-overflow: ellipsis;
		min-width: 0;
	}
	h2.late {
		color: var(--danger);
	}
	.sub,
	.n {
		font-size: 13px;
		color: var(--muted);
		white-space: nowrap;
	}
	.sub {
		overflow: hidden;
		text-overflow: ellipsis;
		flex: 0 4 auto;
		min-width: 0;
	}
	.n {
		margin-left: auto;
		padding-right: 8px;
		font-variant-numeric: tabular-nums;
	}
	header button {
		width: 32px;
		height: 32px;
		margin-left: -8px;
		border: 0;
		border-radius: 50%;
		background: none;
		color: var(--muted);
		display: grid;
		place-items: center;
		flex: none;
	}
	header button:hover {
		background: var(--neutral-container);
		color: var(--text);
	}
	.cards {
		flex: 1;
		min-height: 0;
		overflow-y: auto;
		display: flex;
		flex-direction: column;
		gap: 7px;
		padding: 2px 8px 12px;
		scrollbar-width: thin;
		outline: none;
	}
	.cards > :global(*) {
		flex: none;
	}
	.more {
		border: 0;
		border-radius: 12px;
		padding: 9px 12px;
		background: transparent;
		font-size: 13.5px;
		font-weight: 500;
	}
	.more:hover {
		background: var(--neutral-container);
	}
	.more span {
		color: var(--muted);
		font-weight: 400;
	}
</style>
