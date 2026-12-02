<script lang="ts">
	import { tableMarkdown, tableOf, type Embed } from '$lib/logic/notes/liveMarkdown';
	import type { ColumnAlign } from '$lib/logic/notes/markdownBlocks';
	import Icon from '$lib/ui/components/Icon.svelte';
	import { drawDiagram, lookOf } from './diagrams';
	import { drawFormula } from './math';

	/**
	 * The editor of a part of a note drawn whole (ui/notes/EmbedPanel.kt), coming down from the top of the note: a code
	 * block's code and language, a diagram's code with the diagram drawn above it, a formula with itself drawn above it,
	 * a table's cells, rows and columns. Code, diagrams and formulas are written with nothing corrected. Closing it (its
	 * tick, Esc, a click under it) keeps what was written ([ondone]: the new source and language); [ondelete] takes the
	 * part away.
	 */
	let {
		embed,
		ondone,
		ondelete
	}: {
		embed: Embed;
		ondone: (source: string, info: string) => void;
		ondelete: () => void;
	} = $props();

	const NAMES = { code: 'Code', diagram: 'Diagram', math: 'Formula', formula: 'Inline formula', table: 'Table' } as const;
	const ICONS = { code: 'codeBlock', diagram: 'diagram', math: 'formula', formula: 'formula', table: 'table' } as const;
	const name = $derived(NAMES[embed.kind]);

	// svelte-ignore state_referenced_locally (a panel is made for one part: see {#key} where it is used)
	let source = $state(embed.source.replace(/^\n+|\n+$/gu, ''));
	// svelte-ignore state_referenced_locally
	let info = $state(embed.info);
	// svelte-ignore state_referenced_locally
	const table = embed.kind === 'table' ? tableOf(embed.source) : null;
	/** A table's rows, its header first, each a list of cells. */
	let cells = $state<string[][]>(table ? [table.header, ...table.rows].map((r) => [...r]) : []);
	let aligns = $state<ColumnAlign[]>(table ? [...table.aligns] : []);
	/** The cell being written: its row (0 the header) and column. */
	let at = $state<[number, number] | null>(null);

	/** What the part holds now, as it is written in the note. */
	function result(): string {
		if (embed.kind !== 'table' || cells.length === 0) return source;
		return tableMarkdown({ header: cells[0], aligns, rows: cells.slice(1) });
	}

	function done() {
		ondone(result(), info);
	}

	function addRow() {
		const columns = cells[0]?.length ?? 1;
		const after = Math.max(0, at?.[0] ?? cells.length - 1);
		cells.splice(after + 1, 0, Array(columns).fill(''));
	}
	function addColumn() {
		const after = at?.[1] ?? aligns.length - 1;
		for (const r of cells) r.splice(after + 1, 0, '');
		aligns.splice(after + 1, 0, 'Start');
	}
	function removeRow() {
		const r = at?.[0];
		if (r == null || r === 0 || cells.length <= 2) return;
		cells.splice(r, 1);
		at = null;
	}
	function removeColumn() {
		const c = at?.[1];
		if (c == null || aligns.length <= 1) return;
		for (const r of cells) r.splice(c, 1);
		aligns.splice(c, 1);
		at = null;
	}
	/** The column being written lines up to the start, the middle, the end, then the start again. */
	function align() {
		const c = at?.[1];
		if (c == null) return;
		const order: ColumnAlign[] = ['Start', 'Center', 'End'];
		aligns[c] = order[(order.indexOf(aligns[c]) + 1) % order.length];
	}
	const alignHere = $derived(at ? aligns[at[1]] : null);

	let copied = $state(false);
	async function copy() {
		try {
			await navigator.clipboard.writeText(result());
		} catch {
			return;
		}
		copied = true;
		setTimeout(() => (copied = false), 1500);
	}

	// ---- what it draws, above what is written ----
	let shown = $state<HTMLElement>();
	/** The formula drawn as it is written; why not, when it can't be. */
	let formulaState = $state<'empty' | 'drawn' | 'failed'>('empty');
	$effect(() => {
		const box = shown;
		const latex = source.trim();
		if (!box || (embed.kind !== 'math' && embed.kind !== 'formula')) return;
		box.replaceChildren();
		if (latex === '') {
			formulaState = 'empty';
			return;
		}
		formulaState = 'failed';
		let current = true;
		drawFormula(latex, embed.kind === 'math', (f) => {
			if (!current) return;
			box.replaceChildren(f);
			formulaState = 'drawn';
		});
		return () => void (current = false);
	});
	let diagramFailed = $state<string | null>(null);
	$effect(() => {
		const box = shown;
		const code = source;
		if (!box || embed.kind !== 'diagram') return;
		// drawn again once writing stops a moment: each drawing takes a while
		const stop = new AbortController();
		const timer = setTimeout(() => {
			void drawDiagram(code, lookOf(box), stop.signal).then((d) => {
				if (stop.signal.aborted || !d) return;
				if (d.kind === 'failed') {
					diagramFailed = d.reason;
					return;
				}
				diagramFailed = null;
				const img = document.createElement('img');
				img.src = d.src;
				img.alt = 'Diagram';
				box.replaceChildren(img);
			});
		}, 600);
		return () => {
			clearTimeout(timer);
			stop.abort();
		};
	});

	let el = $state<HTMLDialogElement>();
	$effect(() => {
		if (el && !el.open) el.showModal();
	});
</script>

<!-- a click under the panel closes it, keeping what was written -->
<dialog
	bind:this={el}
	class="panel"
	aria-label={name}
	oncancel={(e) => {
		e.preventDefault();
		done();
	}}
	onclick={(e) => {
		if (e.target === el) done();
	}}
>
	<div class="sheet">
		<div class="top">
			<Icon name={ICONS[embed.kind]} size={20} />
			<h2>{name}</h2>
			{#if embed.kind === 'code' || embed.kind === 'diagram'}
				<button class="round" aria-label={copied ? 'Copied' : 'Copy code'} title="Copy the code" onclick={copy}><Icon name={copied ? 'check' : 'copy'} size={18} /></button>
			{/if}
			<button class="round" aria-label={`Delete ${name.toLowerCase()}`} title="Delete" onclick={ondelete}><Icon name="trash" size={18} /></button>
			<button class="round strong" aria-label="Done" title="Done (Esc)" onclick={done}><Icon name="check" size={18} /></button>
		</div>
		<div class="body">
			{#if embed.kind === 'table'}
				<div class="grid" role="grid" aria-label="Table">
					{#each cells as row, r (r)}
						<div class="trow" role="row">
							{#each row as _, c (c)}
								<input
									class="cell"
									class:head={r === 0}
									class:here={at?.[0] === r && at?.[1] === c}
									style:text-align={aligns[c] === 'Center' ? 'center' : aligns[c] === 'End' ? 'right' : 'left'}
									aria-label={`Row ${r + 1}, column ${c + 1}`}
									bind:value={cells[r][c]}
									onfocus={() => (at = [r, c])}
								/>
							{/each}
						</div>
					{/each}
				</div>
				<div class="tools">
					<button onclick={addRow} aria-label="Add row"><Icon name="plus" size={16} />Row</button>
					<button onclick={addColumn} aria-label="Add column"><Icon name="plus" size={16} />Column</button>
					<button onclick={removeRow} aria-label="Remove row" disabled={at == null || at[0] === 0 || cells.length <= 2}><Icon name="minus" size={16} />Row</button>
					<button onclick={removeColumn} aria-label="Remove column" disabled={at == null || aligns.length <= 1}><Icon name="minus" size={16} />Column</button>
					<button onclick={align} aria-label="Line up column" disabled={alignHere == null}
						><Icon name="table" size={16} />{alignHere === 'Center' ? 'Centred' : alignHere === 'End' ? 'To the end' : 'To the start'}</button
					>
				</div>
			{:else}
				{#if embed.kind === 'math' || embed.kind === 'formula'}
					<div class="shown formula" aria-live="polite">
						<div bind:this={shown}></div>
						{#if formulaState === 'empty'}<span class="hint">The formula shows here as you write it</span>
						{:else if formulaState === 'failed'}<span class="hint">Not a formula that can be drawn yet</span>{/if}
					</div>
				{:else if embed.kind === 'diagram'}
					<div class="shown diagram">
						<div bind:this={shown}></div>
						{#if diagramFailed}<span class="hint">{diagramFailed}</span>{/if}
					</div>
				{/if}
				{#if embed.kind === 'code'}
					<input class="field lang" aria-label="Language" placeholder="Language (kotlin, python…)" bind:value={info} spellcheck="false" autocapitalize="off" autocomplete="off" />
				{/if}
				<!-- svelte-ignore a11y_autofocus (the panel is opened to write in it) -->
				<textarea
					class="field code"
					aria-label={embed.kind === 'code' ? 'Code' : embed.kind === 'diagram' ? 'Mermaid code' : 'LaTeX'}
					placeholder="Write here"
					bind:value={source}
					rows={Math.min(14, Math.max(embed.kind === 'formula' ? 2 : 4, source.split('\n').length + 1))}
					spellcheck="false"
					autocapitalize="off"
					autocomplete="off"
					autofocus
					onkeydown={(e) => {
						// Ctrl Enter: done, as the tick
						if (e.key === 'Enter' && (e.ctrlKey || e.metaKey)) {
							e.preventDefault();
							done();
						}
					}}
				></textarea>
			{/if}
		</div>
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
		flex: 1;
		margin: 0;
		font-size: 17px;
		font-weight: 600;
	}
	.round {
		width: 40px;
		height: 40px;
		border-radius: 50%;
		border: 0;
		background: var(--neutral-container);
		color: var(--text);
		display: grid;
		place-items: center;
		cursor: pointer;
	}
	.round:hover {
		background: color-mix(in srgb, var(--neutral-container) 88%, var(--text));
	}
	.round.strong {
		background: var(--accent, var(--main));
		color: #fff;
	}
	.body {
		min-height: 0;
		overflow: auto;
		display: flex;
		flex-direction: column;
		gap: 10px;
	}
	.field {
		width: 100%;
		box-sizing: border-box;
		border: 0;
		border-radius: 14px;
		background: var(--neutral-container);
		color: var(--text);
		padding: 12px 14px;
		font-family: ui-monospace, 'JetBrains Mono', 'DejaVu Sans Mono', monospace;
		font-size: 15px;
		line-height: 1.4;
		outline: none;
	}
	.field:focus-visible {
		box-shadow: 0 0 0 2px var(--accent, var(--main));
	}
	.lang {
		font-size: 13px;
	}
	textarea.field {
		resize: vertical;
		white-space: pre;
		overflow: auto;
	}
	.shown {
		min-height: 64px;
		border-radius: 14px;
		background: var(--neutral-container);
		padding: 12px;
		display: grid;
		place-items: center;
		overflow: auto;
		--ground: var(--neutral-container);
	}
	.shown.diagram {
		max-height: 260px;
	}
	.shown.diagram :global(img) {
		max-width: 100%;
		max-height: 236px;
	}
	.shown :global(.katex-display) {
		margin: 0;
	}
	.formula :global(.katex) {
		font-size: 1.3em;
	}
	.hint {
		font-size: 14px;
		color: var(--muted);
	}
	.grid {
		overflow-x: auto;
		display: flex;
		flex-direction: column;
	}
	.trow {
		display: flex;
	}
	.cell {
		flex: none;
		width: 136px;
		margin: 2px;
		box-sizing: border-box;
		padding: 8px 10px;
		border-radius: 8px;
		border: 1px solid color-mix(in srgb, var(--text) 20%, transparent);
		background: transparent;
		color: var(--text);
		font: inherit;
		font-size: 15px;
		outline: none;
	}
	.cell.head {
		background: var(--neutral-container);
		font-weight: 600;
	}
	.cell.here {
		border: 2px solid color-mix(in srgb, var(--text) 80%, transparent);
	}
	.tools {
		display: flex;
		flex-wrap: wrap;
		gap: 8px;
	}
	.tools button {
		display: inline-flex;
		align-items: center;
		gap: 6px;
		border: 0;
		border-radius: 20px;
		padding: 9px 14px;
		background: var(--neutral-container);
		color: var(--text);
		font: inherit;
		font-size: 14px;
		cursor: pointer;
	}
	.tools button:disabled {
		opacity: 0.4;
		cursor: default;
	}
</style>
