<script lang="ts">
	import type { DrawnBlock } from '$lib/logic/notes/preview';
	import Inline from './Inline.svelte';
	import { readBlocks } from './markdownClient';

	/**
	 * A note's text as it reads: nodes built from its blocks, never HTML from the text. A long note's blocks come from
	 * the markdown worker, and are drawn a slice at a time, so the page never waits on them.
	 */
	let {
		body,
		skipLine = null,
		ontodo = undefined,
		ontag = undefined
	}: { body: string; skipLine?: number | null; ontodo?: (line: number) => void; ontag?: (tag: string) => void } = $props();

	const SLICE = 150;
	let blocks = $state.raw<DrawnBlock[]>([]);
	let shown = $state(SLICE);
	let reading = $state(false);
	let folded = $state<Record<number, boolean>>({});
	let generation = 0;

	$effect(() => {
		const text = body;
		const skip = skipLine;
		const mine = ++generation;
		const r = readBlocks(text, skip);
		if (Array.isArray(r)) {
			blocks = r;
			reading = false;
		} else {
			reading = true;
			r.then((b) => {
				if (mine !== generation) return;
				blocks = b;
				reading = false;
			}).catch(() => (reading = false));
		}
	});

	// the next slice after each frame, until every block is drawn
	$effect(() => {
		const total = blocks.length;
		if (shown >= total) return;
		const handle = requestAnimationFrame(() => (shown = Math.min(total, shown + SLICE)));
		return () => cancelAnimationFrame(handle);
	});

	const visible = $derived(blocks.length > shown ? blocks.slice(0, shown) : blocks);

	function foldedAt(b: DrawnBlock): boolean {
		return folded[b.line] ?? b.callout?.fold === '-';
	}
</script>

<div class="md" aria-busy={reading}>
	{#each visible as b (b.line)}
		{#if b.kind === 'H1'}
			<h2 class="h1"><Inline segs={b.segs} {ontag} /></h2>
		{:else if b.kind === 'H2'}
			<h3 class="h2"><Inline segs={b.segs} {ontag} /></h3>
		{:else if b.kind === 'H3'}
			<h4 class="h3"><Inline segs={b.segs} {ontag} /></h4>
		{:else if b.kind === 'Bullet'}
			<div class="item" style:margin-left={`${b.level * 28}px`}><span class="bullet" class:hollow={b.level % 2 === 1}></span><span><Inline segs={b.segs} {ontag} /></span></div>
		{:else if b.kind === 'Numbered'}
			<div class="item" style:margin-left={`${b.level * 28}px`}><span class="num">{b.marker}</span><span><Inline segs={b.segs} {ontag} /></span></div>
		{:else if b.kind === 'Todo'}
			<label class="item todo" class:done={b.done} style:margin-left={`${b.level * 28}px`}>
				<input type="checkbox" checked={b.done} disabled={!ontodo} onchange={() => ontodo?.(b.line)} />
				<span><Inline segs={b.segs} {ontag} /></span>
			</label>
		{:else if b.kind === 'Quote'}
			{#if b.callout}
				<div class="callout" class:folded={foldedAt(b)}>
					{#if b.callout.fold}
						<button class="callout-title" aria-expanded={!foldedAt(b)} onclick={() => (folded = { ...folded, [b.line]: !foldedAt(b) })}
							>{b.callout.title || b.callout.kind.charAt(0) + b.callout.kind.slice(1).toLowerCase()}</button
						>
					{:else}
						<div class="callout-title">{b.callout.title || b.callout.kind.charAt(0) + b.callout.kind.slice(1).toLowerCase()}</div>
					{/if}
					{#if !foldedAt(b)}
						{#each b.lines ?? [] as l, i (i)}<p><Inline segs={l} {ontag} /></p>{/each}
					{/if}
				</div>
			{:else}
				<blockquote style:margin-left={`${b.level * 18}px`}>
					{#each b.lines ?? [] as l, i (i)}<p><Inline segs={l} {ontag} /></p>{/each}
				</blockquote>
			{/if}
		{:else if b.kind === 'Code'}
			<pre class="code" data-lang={b.marker || undefined}><code>{b.raw}</code></pre>
		{:else if b.kind === 'Math'}
			<pre class="math"><code>{b.raw}</code></pre>
		{:else if b.kind === 'Rule'}
			<hr />
		{:else if b.kind === 'Table' && b.table}
			<div class="table-wrap">
				<table>
					<thead>
						<tr>{#each b.table.header as c, i (i)}<th style:text-align={b.table.aligns[i] === 'Center' ? 'center' : b.table.aligns[i] === 'End' ? 'right' : 'left'}><Inline segs={c} /></th>{/each}</tr>
					</thead>
					<tbody>
						{#each b.table.rows as r, ri (ri)}
							<tr>{#each r as c, i (i)}<td style:text-align={b.table.aligns[i] === 'Center' ? 'center' : b.table.aligns[i] === 'End' ? 'right' : 'left'}><Inline segs={c} /></td>{/each}</tr>
						{/each}
					</tbody>
				</table>
			</div>
		{:else if b.kind === 'Footnote'}
			<div class="footnote"><sup>{b.level || b.marker}</sup> <Inline segs={b.segs} /></div>
		{:else}
			<p class="para"><Inline segs={b.segs} {ontag} /></p>
		{/if}
	{/each}
</div>

<style>
	.md {
		display: flex;
		flex-direction: column;
		gap: var(--md-gap, 14px);
		font-size: var(--md-size, 19px);
		line-height: 1.5;
		overflow-wrap: anywhere;
	}
	h2,
	h3,
	h4,
	p {
		margin: 0;
	}
	.h1 {
		font-size: 1.45em;
		line-height: 1.2;
		font-weight: 700;
		margin-top: 0.3em;
	}
	.h2 {
		font-size: 1.2em;
		font-weight: 700;
		margin-top: 0.2em;
	}
	.h3 {
		font-size: 1.05em;
		font-weight: 700;
	}
	.item {
		display: flex;
		align-items: flex-start;
		gap: 14px;
	}
	.bullet {
		width: 7px;
		height: 7px;
		border-radius: 50%;
		background: currentColor;
		margin: 0.62em 8px 0 7px;
		flex: none;
	}
	.bullet.hollow {
		background: transparent;
		box-shadow: inset 0 0 0 1.5px currentColor;
	}
	.num {
		min-width: 22px;
		text-align: right;
		flex: none;
	}
	.todo input {
		width: 22px;
		height: 22px;
		margin: 0.2em 0 0;
		accent-color: currentColor;
		flex: none;
		cursor: pointer;
	}
	.todo.done span {
		text-decoration: line-through;
		opacity: 0.75;
	}
	blockquote {
		margin: 0;
		padding-left: 16px;
		border-left: 3px solid color-mix(in srgb, currentColor 45%, transparent);
		opacity: 0.92;
	}
	.callout {
		border-radius: 14px;
		background: color-mix(in srgb, currentColor 10%, transparent);
		padding: 12px 16px;
		display: flex;
		flex-direction: column;
		gap: 6px;
	}
	.callout-title {
		font-weight: 700;
		border: 0;
		background: none;
		padding: 0;
		text-align: left;
		font-size: inherit;
		color: inherit;
	}
	button.callout-title::before {
		content: '▸ ';
	}
	button.callout-title[aria-expanded='true']::before {
		content: '▾ ';
	}
	pre {
		margin: 0;
		padding: 12px 14px;
		border-radius: 12px;
		background: color-mix(in srgb, currentColor 10%, transparent);
		overflow-x: auto;
		font-size: 0.75em;
		line-height: 1.5;
	}
	code {
		font-family: ui-monospace, 'JetBrains Mono', 'DejaVu Sans Mono', monospace;
	}
	.math {
		text-align: center;
		font-style: italic;
	}
	hr {
		width: 100%;
		border: 0;
		border-top: 1.5px solid color-mix(in srgb, currentColor 30%, transparent);
		margin: 4px 0;
	}
	.table-wrap {
		overflow-x: auto;
	}
	table {
		border-collapse: collapse;
		font-size: 0.85em;
		min-width: 100%;
	}
	th {
		background: color-mix(in srgb, currentColor 12%, transparent);
		font-weight: 700;
	}
	th,
	td {
		padding: 6px 12px;
		border-bottom: 1px solid color-mix(in srgb, currentColor 22%, transparent);
	}
	.footnote {
		font-size: 0.8em;
		opacity: 0.85;
		border-top: 1px solid color-mix(in srgb, currentColor 25%, transparent);
		padding-top: 8px;
	}
</style>
