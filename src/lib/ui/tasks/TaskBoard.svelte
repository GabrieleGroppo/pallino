<script lang="ts">
	import type { Space } from '$lib/data/spaces/Space';
	import type { TaskId } from '$lib/data/ids';
	import SpaceIcon from '$lib/ui/spaces/SpaceIcon.svelte';
	import Icon from '$lib/ui/components/Icon.svelte';
	import { longPress, touch, type Hold } from '$lib/ui/components/longPress';
	import { spaceStyle } from '$lib/ui/theme/palettes';
	import TaskCard from './TaskCard.svelte';
	import type { BoardCard, BoardColumn, BoardGroup } from './taskBoard';

	/**
	 * The tasks as a board: a column for each status, day, priority, project, person or space ([group]), side by side,
	 * the board scrolling sideways and each column down. A card dragged to another column is changed to be of it
	 * ([onmove]); the columns that can't take it go faint while it is dragged ([canMove]). With a mouse it is the
	 * browser's dragging; with a finger, a long press opens the card's menu ([onpress]) and, if the finger then moves,
	 * the menu goes ([onlift]) and the card follows it, the board going sideways near its edges.
	 */
	let {
		columns,
		group,
		space,
		selectedId,
		armed,
		today,
		myInitials,
		ready,
		canMove,
		onopen,
		ontoggle,
		onmove,
		oncontextmenu,
		onpress,
		onlift
	}: {
		columns: BoardColumn[];
		group: BoardGroup;
		/** The space shown (the board's colours), or null for all. */
		space: Space | null;
		selectedId: TaskId | null;
		armed: TaskId | null;
		today: number;
		myInitials: string;
		ready: boolean;
		canMove: (card: BoardCard, column: BoardColumn) => boolean;
		onopen: (card: BoardCard) => void;
		ontoggle: (card: BoardCard) => void;
		onmove: (card: BoardCard, column: BoardColumn) => void;
		oncontextmenu: (e: MouseEvent) => void;
		/** A long press on a card: its menu. */
		onpress: (at: Hold) => void;
		/** A card held starts to move with the finger: its menu goes. */
		onlift: () => void;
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

	let dragging = $state.raw<BoardCard | null>(null);
	let over = $state<string | null>(null);
	let boardEl = $state<HTMLElement>();

	function start(card: BoardCard, e: DragEvent) {
		if (!e.dataTransfer) return;
		e.dataTransfer.effectAllowed = 'move';
		// Firefox drags only with something in it
		e.dataTransfer.setData('text/plain', card.task.title);
		dragging = card;
	}

	function end() {
		dragging = null;
		over = null;
	}

	function dragover(c: BoardColumn, e: DragEvent) {
		if (!dragging) return;
		edgeScroll(e);
		if (!canMove(dragging, c)) {
			over = null;
			return;
		}
		e.preventDefault();
		if (e.dataTransfer) e.dataTransfer.dropEffect = 'move';
		over = c.key;
	}

	function drop(c: BoardColumn, e: DragEvent) {
		e.preventDefault();
		const card = dragging;
		end();
		if (card && canMove(card, c)) onmove(card, c);
	}

	// ---- with a finger: a card held, then dragged ----
	/** The copy of the card that goes with the finger, and where the finger took it. */
	let ghost: { el: HTMLElement; dx: number; dy: number } | null = null;
	/** The board going sideways while the finger is near one of its edges: -1, 0 or 1. */
	let drift = 0;
	let driftFrame = 0;
	/** Where the finger is: the column under it changes as the board goes sideways. */
	let finger = { x: 0, y: 0 };
	// a board left while a card is held (another page): its copy goes too
	$effect(() => () => ghost?.el.remove());

	function cardOf(el: HTMLElement): BoardCard | null {
		const id = el.dataset.task;
		for (const c of columns) for (const t of c.tasks) if (t.id === id) return c.card(t);
		return null;
	}

	function columnAt(x: number, y: number): BoardColumn | null {
		const key = document.elementFromPoint(x, y)?.closest<HTMLElement>('[data-column]')?.dataset.column;
		return columns.find((c) => c.key === key) ?? null;
	}

	function fingerMove(x: number, y: number, hold: Hold) {
		if (!dragging) {
			if (Math.hypot(x - hold.x, y - hold.y) < 12) return;
			const card = cardOf(hold.el);
			if (!card) return;
			onlift();
			dragging = card;
			const r = hold.el.getBoundingClientRect();
			const el = hold.el.cloneNode(true) as HTMLElement;
			el.classList.add('ghost');
			el.removeAttribute('data-task');
			el.setAttribute('aria-hidden', 'true');
			Object.assign(el.style, { position: 'fixed', left: '0', top: '0', width: `${r.width}px`, margin: '0', zIndex: '60', pointerEvents: 'none' });
			document.body.append(el);
			ghost = { el, dx: hold.x - r.left, dy: hold.y - r.top };
		}
		if (ghost) ghost.el.style.transform = `translate(${x - ghost.dx}px, ${y - ghost.dy}px) rotate(2deg) scale(1.03)`;
		finger = { x, y };
		overAt(x, y);
		const r = boardEl?.getBoundingClientRect();
		drift = !r ? 0 : x < r.left + 48 ? -1 : x > r.right - 48 ? 1 : 0;
		if (drift !== 0 && driftFrame === 0) driftFrame = requestAnimationFrame(driftOn);
	}

	function overAt(x: number, y: number) {
		const c = columnAt(x, y);
		over = c && dragging && canMove(dragging, c) ? c.key : null;
	}

	function driftOn() {
		driftFrame = 0;
		if (drift === 0 || !boardEl || !dragging) return;
		boardEl.scrollLeft += drift * 9;
		overAt(finger.x, finger.y);
		driftFrame = requestAnimationFrame(driftOn);
	}

	function fingerUp(x: number, y: number, _hold: Hold, cancelled: boolean) {
		const card = dragging;
		const c = cancelled ? null : columnAt(x, y);
		ghost?.el.remove();
		ghost = null;
		drift = 0;
		cancelAnimationFrame(driftFrame);
		driftFrame = 0;
		end();
		if (card && c && canMove(card, c)) onmove(card, c);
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

<!-- svelte-ignore a11y_no_static_element_interactions (the right click is the cards' own menu; the keyboard has the task's page) -->
<div
	class="board"
	class:dragging={dragging != null}
	bind:this={boardEl}
	use:longPress={{ selector: '[data-task]', onpress, onmove: fingerMove, onrelease: fingerUp }}
	style={spaceStyle(space)}
	data-ready={ready ? 'true' : undefined}
	{oncontextmenu}
	ondragleave={(e) => {
		if (!boardEl?.contains(e.relatedTarget as Node | null)) over = null;
	}}
>
	{#each columns as c (c.key)}
		{@const shown = c.tasks.slice(0, limitOf(c)).map(c.card)}
		{@const closed = dragging != null && !canMove(dragging, c) && !c.tasks.some((t) => t.id === dragging!.key)}
		<section
			class="column"
			class:over={over === c.key}
			class:closed
			class:tinted={c.space != null}
			style={c.space ? spaceStyle(c.space) : undefined}
			aria-label={c.label}
			data-column={c.key}
			ondragover={(e) => dragover(c, e)}
			ondrop={(e) => drop(c, e)}
		>
			<header>
				{#if c.space && group === 'space'}<SpaceIcon space={c.space} size={17} />{:else}<Icon name={c.icon} size={17} />{/if}
				<h2>{c.label}</h2>
				{#if c.sub}<span class="sub">{c.sub}</span>{/if}
				<span class="n" aria-label={`${c.tasks.length} tasks`}>{c.tasks.length}</span>
			</header>
			<div class="cards" role="listbox" aria-label={c.label} tabindex="-1">
				{#each shown as card (card.key)}
					<TaskCard
						{card}
						{group}
						selected={card.key === selectedId}
						armed={card.key === armed}
						dragged={dragging?.key === card.key}
						{today}
						{myInitials}
						draggable={!touch.current}
						onopen={() => onopen(card)}
						ontoggle={() => ontoggle(card)}
						ondragstart={(e) => start(card, e)}
						ondragend={end}
					/>
				{/each}
				{#if c.tasks.length > shown.length}
					<button class="more" use:nearEnd={shown.length} onclick={() => grow(c)}>
						Show {Math.min(STEP, c.tasks.length - shown.length)} more <span>of {c.tasks.length - shown.length}</span>
					</button>
				{/if}
				{#if c.tasks.length === 0}
					<p class="empty">{over === c.key ? 'Drop it here' : c.open ? 'No tasks' : 'Nothing here'}</p>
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
		gap: 14px;
		padding: 6px var(--workspace-gutter) 18px;
		overflow-x: auto;
		overflow-y: hidden;
		scrollbar-width: thin;
		outline: none;
	}
	/* a finger dragging a card: the board goes where it is taken, not to the nearest column */
	.board.dragging {
		scroll-snap-type: none;
	}
	.column {
		flex: 0 0 300px;
		min-height: 0;
		display: flex;
		flex-direction: column;
		border-radius: 12px;
		background: var(--workspace-toolbar);
		border: 1px solid var(--line);
		transition:
			opacity 0.12s ease,
			box-shadow 0.12s ease,
			background-color 0.12s ease;
	}
	/* a project's or a space's column, in its colours */
	/*
	 * On a computer the board is centred under the header: three columns fill its width, fewer stay together in the
	 * middle, and more go past it and scroll, the margins then nothing.
	 */
	@media (min-width: 861px) {
		.column {
			flex: 1 0 300px;
			max-width: calc((var(--workspace-content) - 28px) / 3);
		}
		.column:first-child {
			margin-left: auto;
		}
		.column:last-child {
			margin-right: auto;
		}
	}
	.column.tinted {
		background: color-mix(in srgb, var(--tint) 28%, var(--workspace-toolbar));
	}
	.column.over {
		box-shadow: inset 0 0 0 2px var(--main);
		background: color-mix(in srgb, var(--tint) 70%, var(--chip));
	}
	.column.closed {
		opacity: 0.45;
	}
	header {
		display: flex;
		align-items: center;
		gap: 8px;
		padding: 14px 14px 10px 16px;
		color: var(--ink);
		min-width: 0;
	}
	h2 {
		margin: 0;
		font-size: 15px;
		font-weight: 700;
		color: var(--text);
		white-space: nowrap;
		overflow: hidden;
		text-overflow: ellipsis;
		min-width: 0;
	}
	.sub {
		font-size: 12.5px;
		color: var(--muted);
		white-space: nowrap;
		overflow: hidden;
		text-overflow: ellipsis;
		min-width: 0;
		flex: 0 1 auto;
	}
	.n {
		margin-left: auto;
		min-width: 24px;
		height: 22px;
		padding: 0 7px;
		border-radius: 11px;
		background: var(--surface);
		color: var(--muted);
		font-size: 12.5px;
		font-weight: 700;
		display: flex;
		align-items: center;
		justify-content: center;
		flex: none;
	}
	.cards {
		flex: 1;
		min-height: 0;
		overflow-y: auto;
		display: flex;
		flex-direction: column;
		gap: 8px;
		padding: 2px 10px 12px;
		scrollbar-width: thin;
		outline: none;
	}
	.more {
		border: 0;
		border-radius: 12px;
		padding: 9px 12px;
		background: transparent;
		color: var(--ink);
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
	.empty {
		margin: 0;
		padding: 18px 12px;
		border: 1.5px dashed color-mix(in srgb, var(--outline) 40%, transparent);
		border-radius: 14px;
		text-align: center;
		font-size: 13.5px;
		color: var(--faint);
	}
	.over .empty {
		border-color: var(--main);
		color: var(--ink);
	}
	@media (max-width: 860px) {
		.board {
			padding: 6px var(--workspace-gutter) 14px;
			gap: 10px;
			scroll-snap-type: x mandatory;
			scrollbar-width: none;
		}
		.column {
			flex-basis: min(300px, calc(100vw - 48px));
			scroll-snap-align: center;
		}
	}
</style>
