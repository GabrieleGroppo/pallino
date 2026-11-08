<script lang="ts">
	import type { DrawnBlock } from '$lib/logic/notes/preview';
	import Inline from './Inline.svelte';
	import { formula } from './math';

	/** One block of a note's preview, as nodes: a heading, an item, a to-do, a quote or callout, code, a table… */
	let {
		block: b,
		folded,
		onfold,
		ontodo = undefined,
		ontag = undefined
	}: {
		block: DrawnBlock;
		folded: boolean;
		onfold: () => void;
		ontodo?: (line: number) => void;
		ontag?: (tag: string) => void;
	} = $props();

	const align = (a: string | undefined) => (a === 'Center' ? 'center' : a === 'End' ? 'right' : 'left');
	const calloutTitle = $derived(b.callout ? b.callout.title || b.callout.kind.charAt(0) + b.callout.kind.slice(1).toLowerCase() : '');
</script>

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
		<div class="callout">
			{#if b.callout.fold}
				<button class="callout-title" aria-expanded={!folded} onclick={onfold}>{calloutTitle}</button>
			{:else}
				<div class="callout-title">{calloutTitle}</div>
			{/if}
			{#if !folded}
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
	<div class="formula" use:formula={b.raw ?? ''}><pre class="math"><code>{b.raw}</code></pre></div>
{:else if b.kind === 'Rule'}
	<hr />
{:else if b.kind === 'Table' && b.table}
	<div class="table-wrap">
		<table>
			<thead>
				<tr>{#each b.table.header as c, i (i)}<th style:text-align={align(b.table.aligns[i])}><Inline segs={c} /></th>{/each}</tr>
			</thead>
			<tbody>
				{#each b.table.rows as r, ri (ri)}
					<tr>{#each r as c, i (i)}<td style:text-align={align(b.table.aligns[i])}><Inline segs={c} /></td>{/each}</tr>
				{/each}
			</tbody>
		</table>
	</div>
{:else if b.kind === 'Footnote'}
	<div class="footnote"><sup>{b.level || b.marker}</sup> <Inline segs={b.segs} /></div>
{:else}
	<p class="para"><Inline segs={b.segs} {ontag} /></p>
{/if}

<style>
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
		padding-top: 0.3em;
	}
	.h2 {
		font-size: 1.2em;
		font-weight: 700;
		padding-top: 0.2em;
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
	/* a formula as written until KaTeX draws it (math.ts), and if it can't: like code */
	.formula:global(.drawn) > pre {
		display: none;
	}
	.formula :global(.drawn-formula) {
		display: block;
		overflow-x: auto;
		overflow-y: hidden;
		padding: 4px 0;
	}
	.formula :global(.katex-display) {
		margin: 0;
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
