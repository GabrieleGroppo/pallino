<script lang="ts">
	import type { DrawnBlock } from '$lib/logic/notes/preview';
	import type { TaskId } from '$lib/data/ids';
	import { isDiagram } from '$lib/logic/notes/diagrams';
	import { calloutLook } from '$lib/logic/notes/callouts';
	import Icon from '$lib/ui/components/Icon.svelte';
	import Inline from './Inline.svelte';
	import NoteDiagram from './NoteDiagram.svelte';
	import NotePicture from './NotePicture.svelte';
	import { formula } from './math';
	import { buildCode } from './codeColors';
	import { onLanguage } from './codeLanguages';
	import NoteTaskBlock from './NoteTaskBlock.svelte';
	import { noteTasksHere } from './noteTasks.svelte';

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

	const tasks = noteTasksHere();
	const align = (a: string | undefined) => (a === 'Center' ? 'center' : a === 'End' ? 'right' : 'left');
	const look = $derived(b.callout ? calloutLook(b.callout.kind) : null);

	/* the code in the colours of its language, once it is read */
	function coloured(at: HTMLElement, code: { source: string; info: string }) {
		const draw = () => buildCode(at, code.source, code.info);
		draw();
		const off = onLanguage(draw);
		return {
			update(next: typeof code) {
				code = next;
				draw();
			},
			destroy: () => void off()
		};
	}

	/* Copy takes a code block whole, as on the phone (NotePreview.CodeBlock); a selection still takes a part of it */
	let copied = $state(false);
	let copiedTimer: ReturnType<typeof setTimeout> | undefined;
	async function copyCode() {
		try {
			await navigator.clipboard.writeText(b.raw ?? '');
		} catch {
			return;
		}
		copied = true;
		clearTimeout(copiedTimer);
		copiedTimer = setTimeout(() => (copied = false), 1500);
	}
</script>

{#snippet code()}<div class="code-wrap">
		<pre class="code" data-lang={b.marker || undefined}><code use:coloured={{ source: b.raw ?? '', info: b.marker }}></code></pre>
		<button type="button" class="copy" class:done={copied} aria-label={copied ? 'Copied' : 'Copy code'} title={copied ? 'Copied' : 'Copy the code'} onclick={copyCode}
			><Icon name={copied ? 'check' : 'copy'} size={16} /></button
		>
	</div>{/snippet}

{#if b.kind === 'H1'}
	<h2 class="h1"><Inline segs={b.segs} {ontag} /></h2>
{:else if b.kind === 'H2'}
	<h3 class="h2"><Inline segs={b.segs} {ontag} /></h3>
{:else if b.kind === 'H3'}
	<h4 class="h3" class:h4={(b.level ?? 0) > 0}><Inline segs={b.segs} {ontag} /></h4>
{:else if b.kind === 'Bullet'}
	<div class="item" style:margin-left={`${b.level * 28}px`}><span class="bullet" class:hollow={b.level % 2 === 1}></span><span><Inline segs={b.segs} {ontag} /></span></div>
{:else if b.kind === 'Numbered'}
	<div class="item" style:margin-left={`${b.level * 28}px`}><span class="num">{b.marker}</span><span><Inline segs={b.segs} {ontag} /></span></div>
{:else if b.kind === 'Task'}
	{#if tasks}
		<NoteTaskBlock id={b.marker as TaskId} kept={b.raw ?? ''} actions={tasks} />
	{:else}
		<!-- out of the note's page: the to-do it stands for -->
		<div class="item todo"><input type="checkbox" disabled /><span>{b.raw}</span></div>
	{/if}
{:else if b.kind === 'Todo'}
	<label class="item todo" class:done={b.done} style:margin-left={`${b.level * 28}px`}>
		<input type="checkbox" checked={b.done} disabled={!ontodo} onchange={() => ontodo?.(b.line)} />
		<span><Inline segs={b.segs} {ontag} /></span>
	</label>
{:else if b.kind === 'Quote'}
	{#if b.callout && look}
		<!-- a box in its kind's colour, an edge on the left, its icon and title; "[!TIP]-" starts closed (CalloutBlock.kt) -->
		<div class="callout tone-{look.tone}" style:margin-left={`${b.level * 28}px`} data-callout={b.callout.kind.toLowerCase()}>
			{#if b.callout.fold}
				<button class="callout-head" aria-expanded={!folded} onclick={onfold}>
					<Icon name={look.icon} size={18} />
					<span class="callout-title"><Inline segs={b.title ?? []} {ontag} /></span>
					<span class="chevron" class:open={!folded}><Icon name="chevronDown" size={16} strokeWidth={2.4} /></span>
				</button>
			{:else}
				<div class="callout-head">
					<Icon name={look.icon} size={18} />
					<span class="callout-title"><Inline segs={b.title ?? []} {ontag} /></span>
				</div>
			{/if}
			{#if !folded && (b.lines?.length ?? 0) > 0}
				<div class="callout-text">
					{#each b.lines ?? [] as l, i (i)}<p><Inline segs={l} {ontag} /></p>{/each}
				</div>
			{/if}
		</div>
	{:else}
		<blockquote style:margin-left={`${b.level * 18}px`}>
			{#each b.lines ?? [] as l, i (i)}<p><Inline segs={l} {ontag} /></p>{/each}
		</blockquote>
	{/if}
{:else if b.kind === 'Code'}
	{#if isDiagram(b)}<NoteDiagram source={b.raw ?? ''}>{@render code()}</NoteDiagram>{:else}{@render code()}{/if}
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
{:else if b.kind === 'Image'}
	<div style:margin-left={b.level > 0 ? `${b.level * 28}px` : undefined}><NotePicture path={b.marker} caption={b.segs.map((x) => x.text).join('')} width={b.imageWidth} /></div>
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
	/* clear steps, as in Notion, against a text of 17: # 30, ## 24, ### 20, #### to ###### the text's size,
	   semibold and a little lighter; much more room above a bigger one, so a section starts where it is seen */
	.h1 {
		font-size: 1.75em;
		line-height: 1.25;
		font-weight: 700;
		letter-spacing: -0.015em;
		padding-top: 22px;
	}
	.h2 {
		font-size: 1.4em;
		line-height: 1.3;
		font-weight: 700;
		letter-spacing: -0.01em;
		padding-top: 16px;
	}
	.h3 {
		font-size: 1.18em;
		line-height: 1.35;
		font-weight: 600;
		padding-top: 10px;
	}
	.h3.h4 {
		font-size: 1em;
		line-height: inherit;
		padding-top: 6px;
		color: color-mix(in srgb, currentColor 78%, transparent);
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
	/* the phone's box: rounded, outlined in the text's colour, filled with it when ticked */
	.todo input {
		appearance: none;
		position: relative;
		width: 20px;
		height: 20px;
		margin: 0.26em 2px 0 1px;
		border: 2.25px solid currentColor;
		border-radius: 6px;
		background: transparent;
		flex: none;
		cursor: pointer;
	}
	.todo input:checked {
		background: currentColor;
	}
	.todo input:checked::after {
		content: '';
		position: absolute;
		left: 4.5px;
		top: 0.5px;
		width: 5px;
		height: 10px;
		border: solid var(--c-bg, var(--ground, var(--main)));
		border-width: 0 2.5px 2.5px 0;
		transform: rotate(43deg);
	}
	.todo input:disabled {
		cursor: default;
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
	/* a pale box with dark text in the light theme, a deep one with light text in the dark: the tones are in app.css */
	.callout {
		--c-text: #1b1b21;
		border-radius: 12px;
		background: var(--c-bg);
		color: var(--c-text);
		/* a straight edge on the left, cut by the box's corners */
		box-shadow: inset 4px 0 0 var(--c-accent);
		padding: 10px 14px 10px 16px;
		display: flex;
		flex-direction: column;
		gap: 4px;
	}
	:global(:root[data-theme='dark']) .callout {
		--c-text: #ededf2;
	}
	.callout-head {
		display: flex;
		align-items: center;
		gap: 8px;
		color: var(--c-accent);
		font-weight: 700;
		font-size: 0.88em;
		line-height: 1.35;
		border: 0;
		background: none;
		padding: 0;
		text-align: left;
		width: 100%;
	}
	button.callout-head {
		cursor: pointer;
	}
	.callout-title {
		min-width: 0;
	}
	.chevron {
		display: flex;
		transition: transform 0.15s ease;
	}
	.chevron.open {
		transform: rotate(180deg);
	}
	.callout-text {
		display: flex;
		flex-direction: column;
	}
	.callout :global(.hl) {
		color: #1b1b21;
	}
	.code-wrap {
		position: relative;
	}
	/* in the corner of the code, out of the way of its first line */
	.copy {
		position: absolute;
		top: 6px;
		right: 6px;
		width: 32px;
		height: 32px;
		display: grid;
		place-items: center;
		border: 0;
		border-radius: 9px;
		background: none;
		color: inherit;
		opacity: 0.6;
		cursor: pointer;
	}
	.copy:hover,
	.copy:focus-visible,
	.copy.done {
		opacity: 1;
		background: color-mix(in srgb, currentColor 10%, transparent);
	}
	pre.code {
		padding-right: 44px;
	}
	pre {
		/* as in the editor */
		tab-size: 4;
		margin: 0;
		padding: 12px 14px;
		border-radius: 12px;
		background: color-mix(in srgb, currentColor 10%, transparent);
		overflow-x: auto;
		font-size: 0.75em;
		line-height: 1.5;
	}
	code {
		font-family: var(--code-font);
		font-variant-ligatures: none;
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
