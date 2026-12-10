<script lang="ts">
	import type { OutlinePoint } from '$lib/logic/notes/outline';

	/**
	 * A long note's timeline, on its right on the computer: a point for each heading, the line filled as far as the part
	 * being read; over it, the headings' words. A click goes there. With room beside the text the words are always there.
	 */
	let { points, top, onpick }: { points: OutlinePoint[]; top: number; onpick: (line: number) => void } = $props();

	/** The point the line at the top of the screen is under; -1 before the first. */
	const current = $derived.by(() => {
		let at = -1;
		for (let i = 0; i < points.length && points[i].line <= top; i++) at = i;
		return at;
	});

	let list = $state<HTMLOListElement>();
	// more points than fit: the one being read stays in sight
	$effect(() => {
		const row = list?.children[Math.max(0, current)] as HTMLElement | undefined;
		if (!list || !row) return;
		if (row.offsetTop < list.scrollTop || row.offsetTop + row.offsetHeight > list.scrollTop + list.clientHeight)
			list.scrollTo({ top: row.offsetTop - list.clientHeight / 2, behavior: 'smooth' });
	});
</script>

<nav class="timeline" aria-label="Timeline of the note" style:--count={points.length}>
	<ol bind:this={list}>
		{#each points as p, i (p.line)}
			<li class="l{p.level}" class:passed={i <= current} class:filled={i < current} class:current={i === current}>
				<button aria-current={i === current ? 'location' : undefined} onclick={() => onpick(p.line)}>
					<span class="words">{p.text}</span><span class="dot"></span>
				</button>
			</li>
		{/each}
	</ol>
</nav>

<style>
	.timeline {
		--on: #fff;
		--quiet: rgba(255, 255, 255, 0.4);
		--sheet: color-mix(in srgb, var(--main) 78%, black);
		position: absolute;
		z-index: 3;
		right: 20px;
		top: 50%;
		max-height: calc(100% - 200px);
		transform: translateY(-50%);
		display: flex;
		border-radius: 20px;
		transition: background-color 0.15s ease;
	}
	ol {
		list-style: none;
		margin: 0;
		padding: 8px 0;
		position: relative;
		overflow-x: hidden;
		overflow-y: auto;
		scrollbar-width: none;
	}
	li {
		position: relative;
	}
	/* the line from one point to the next, filled as far as the part being read */
	li:not(:last-child)::after {
		content: '';
		position: absolute;
		right: 15px;
		top: 50%;
		width: 2px;
		height: 100%;
		background: var(--quiet);
	}
	li.filled::after {
		background: var(--on);
	}
	button {
		position: relative;
		z-index: 1;
		width: 100%;
		min-height: clamp(14px, calc((100vh - 320px) / var(--count)), 30px);
		padding: 0 10px;
		border: 0;
		background: none;
		color: var(--on);
		display: flex;
		align-items: center;
		justify-content: flex-end;
		gap: 12px;
		text-align: right;
	}
	.dot {
		width: 12px;
		height: 12px;
		flex: none;
		display: flex;
		align-items: center;
		justify-content: center;
	}
	.dot::before {
		content: '';
		width: 8px;
		height: 8px;
		border-radius: 50%;
		background: var(--sheet);
		border: 2px solid color-mix(in srgb, var(--on) 62%, var(--sheet));
		transition: transform 0.15s ease;
	}
	.l2 .dot::before {
		width: 7px;
		height: 7px;
	}
	.l3 .dot::before {
		width: 5px;
		height: 5px;
		border-width: 1.5px;
	}
	.passed .dot::before {
		background: var(--on);
		border-color: var(--on);
	}
	.current .dot::before {
		transform: scale(1.45);
		box-shadow: 0 0 0 3px color-mix(in srgb, var(--on) 28%, transparent);
	}
	.words {
		max-width: 0;
		opacity: 0;
		overflow: hidden;
		text-overflow: ellipsis;
		white-space: nowrap;
		font-size: 13.5px;
		line-height: 1.3;
		transition: opacity 0.15s ease;
	}
	.l1 .words {
		font-weight: 700;
	}
	.l3 .words {
		font-size: 13px;
		opacity: 0;
	}
	/* under the pointer, or the keyboard: the words, on a sheet of their own over the text */
	.timeline:hover,
	.timeline:focus-within {
		background: var(--sheet);
		box-shadow: 0 10px 30px rgba(0, 0, 0, 0.28);
	}
	.timeline:hover button,
	.timeline:focus-within button {
		min-height: 30px;
	}
	.timeline:hover .words,
	.timeline:focus-within .words {
		max-width: 250px;
		opacity: 0.85;
		padding-left: 12px;
	}
	.timeline:hover .current .words,
	.timeline:focus-within .current .words {
		opacity: 1;
	}
	button:hover .words {
		opacity: 1 !important;
		text-decoration: underline;
		text-underline-offset: 3px;
	}
	button:hover .dot::before {
		transform: scale(1.4);
	}
	button:focus-visible {
		outline: 2px solid var(--on);
		outline-offset: -2px;
		border-radius: 10px;
	}
	/* a page wide enough has room for the words beside the text */
	@container pane (min-width: 1230px) {
		.timeline .words {
			max-width: 168px;
			opacity: 0.66;
		}
		.timeline .current .words {
			opacity: 1;
		}
		.timeline button {
			min-height: clamp(20px, calc((100vh - 320px) / var(--count)), 30px);
		}
		.timeline:hover:not(:focus-within) {
			background: none;
			box-shadow: none;
		}
		.timeline:hover .words {
			max-width: 168px;
			padding-left: 0;
		}
	}
	/* on the grey of low colour, and of a note on the computer (NotePane, data-quiet) */
	:global(:root[data-colour='low']) .timeline,
	:global([data-quiet]) .timeline {
		--on: var(--ink);
		--quiet: color-mix(in srgb, var(--text) 24%, transparent);
		--sheet: var(--elevated);
	}
	@media print {
		.timeline {
			display: none;
		}
	}
</style>
