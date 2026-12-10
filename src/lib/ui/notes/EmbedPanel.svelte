<script lang="ts">
	import { tableMarkdown, tableOf, type Embed } from '$lib/logic/notes/liveMarkdown';
	import type { ColumnAlign } from '$lib/logic/notes/markdownBlocks';
	import Icon from '$lib/ui/components/Icon.svelte';
	import { tick } from 'svelte';

	/**
	 * The editor of a table drawn whole in Live (ui/notes/EmbedPanel.kt), coming down from the top of the note: its
	 * cells, rows and columns. Code, diagrams and formulas are written in the text, as in Obsidian (live.ts): unlike the
	 * phone, only a table comes here. Its Markdown can be written here too (Markdown, over it); rows go over or under
	 * the one being written, the header too, columns before or after. Closing it (its tick, Esc, a click under it) keeps
	 * what was written ([ondone]: the new source, and the part's info as it was); [ondelete] takes the table away.
	 * Loaded when a table is opened.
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

	// svelte-ignore state_referenced_locally (a panel is made for one table: see {#key} where it is used)
	const table = tableOf(embed.source);
	/** A table's rows, its header first, each a list of cells. */
	let cells = $state<string[][]>(table ? [table.header, ...table.rows].map((r) => [...r]) : []);
	let aligns = $state<ColumnAlign[]>(table ? [...table.aligns] : []);
	/** The cell being written: its row (0 the header) and column. */
	let at = $state<[number, number] | null>(null);

	/** Written as Markdown in the panel (its text, [source]), or as cells. */
	let markdown = $state(false);
	let source = $state('');
	/** The Markdown written doesn't read as a table: the cells can't be shown. */
	let unreadable = $state(false);

	/** What the part holds now, as it is written in the note. */
	function result(): string {
		if (markdown) return source;
		if (cells.length === 0) return embed.source;
		return tableMarkdown({ header: cells[0], aligns, rows: cells.slice(1) });
	}

	function done() {
		ondone(result(), embed.info);
	}

	/** From the cells to their Markdown, or back: back only if what is written is still a table. */
	function toggleMarkdown() {
		if (!markdown) {
			source = result();
			unreadable = false;
			markdown = true;
			void tick().then(() => el?.querySelector<HTMLTextAreaElement>('textarea.source')?.focus());
			return;
		}
		const t = tableOf(source);
		if (!t) {
			unreadable = true;
			return;
		}
		cells = [t.header, ...t.rows].map((r) => [...r]);
		aligns = [...t.aligns];
		at = null;
		unreadable = false;
		markdown = false;
	}

	/** The cell at row [r], column [c] written next. */
	function focusCell(r: number, c: number) {
		at = [r, c];
		void tick().then(() => el?.querySelector<HTMLInputElement>(`input[data-cell="${r}-${c}"]`)?.focus());
	}

	/**
	 * A row over the one being written ([above]), or under it; none being written, at the top or the end. Over the
	 * header, the new row is the header and the old one the first of the rows.
	 */
	function addRow(above: boolean) {
		const columns = cells[0]?.length ?? 1;
		const index = above ? (at?.[0] ?? 0) : (at?.[0] ?? cells.length - 1) + 1;
		cells.splice(index, 0, Array(columns).fill(''));
		focusCell(index, at?.[1] ?? 0);
	}
	/** A column before the one being written ([before]), or after it; none being written, at the start or the end. */
	function addColumn(before: boolean) {
		const index = before ? (at?.[1] ?? 0) : (at?.[1] ?? aligns.length - 1) + 1;
		for (const r of cells) r.splice(index, 0, '');
		aligns.splice(index, 0, 'Start');
		focusCell(at?.[0] ?? 0, index);
	}
	/** The row being written goes; the header too, the next row taking its place. */
	function removeRow() {
		const r = at?.[0];
		if (r == null || cells.length <= 2) return;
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

	let el = $state<HTMLDialogElement>();
	$effect(() => {
		if (el && !el.open) el.showModal();
	});
</script>

<!-- a click under the panel closes it, keeping what was written -->
<dialog
	bind:this={el}
	class="panel"
	aria-label="Table"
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
			<Icon name="table" size={20} />
			<h2>Table</h2>
			<button
				class="pill"
				class:on={markdown}
				aria-pressed={markdown}
				title={markdown ? 'Back to the cells' : 'Write its Markdown'}
				onclick={toggleMarkdown}><Icon name="edit" size={16} />Markdown</button
			>
			<button class="round" aria-label="Delete table" title="Delete" onclick={ondelete}><Icon name="trash" size={18} /></button>
			<button class="round strong" aria-label="Done" title="Done (Esc)" onclick={done}><Icon name="check" size={18} /></button>
		</div>
		<div class="body">
			{#if markdown}
				<textarea
					class="source"
					aria-label="Markdown of the table"
					spellcheck="false"
					rows={Math.min(16, Math.max(4, source.split('\n').length + 1))}
					bind:value={source}
					oninput={() => (unreadable = false)}
				></textarea>
				{#if unreadable}<p class="warn" role="alert">This isn't a table any more: a line of cells, then one of dashes (| --- | --- |).</p>{/if}
			{:else}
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
									data-cell={`${r}-${c}`}
									bind:value={cells[r][c]}
									onfocus={() => (at = [r, c])}
								/>
							{/each}
						</div>
					{/each}
				</div>
				<div class="tools">
					<button onclick={() => addRow(true)} aria-label="Add row above" title={at ? 'A row over this one' : 'A row at the top'}><Icon name="plus" size={16} />Row above</button>
					<button onclick={() => addRow(false)} aria-label="Add row below" title={at ? 'A row under this one' : 'A row at the end'}><Icon name="plus" size={16} />Row below</button>
					<button onclick={() => addColumn(true)} aria-label="Add column before" title={at ? 'A column before this one' : 'A column at the start'}><Icon name="plus" size={16} />Column before</button>
					<button onclick={() => addColumn(false)} aria-label="Add column after" title={at ? 'A column after this one' : 'A column at the end'}><Icon name="plus" size={16} />Column after</button>
					<button onclick={removeRow} aria-label="Remove row" disabled={at == null || cells.length <= 2}><Icon name="minus" size={16} />Row</button>
					<button onclick={removeColumn} aria-label="Remove column" disabled={at == null || aligns.length <= 1}><Icon name="minus" size={16} />Column</button>
					<button onclick={align} aria-label="Line up column" disabled={alignHere == null}
						><Icon name="table" size={16} />{alignHere === 'Center' ? 'Centred' : alignHere === 'End' ? 'To the end' : 'To the start'}</button
					>
				</div>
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
	/* the buttons stand out from the sheet by an edge too: their grey alone is hardly lighter than it, in the dark */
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
	.round:hover {
		background: color-mix(in srgb, var(--neutral-container) 82%, var(--text));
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
	.pill:hover {
		background: color-mix(in srgb, var(--neutral-container) 82%, var(--text));
	}
	.pill.on {
		border-color: color-mix(in srgb, var(--text) 80%, transparent);
		background: color-mix(in srgb, var(--neutral-container) 70%, var(--text));
	}
	.source {
		width: 100%;
		box-sizing: border-box;
		resize: vertical;
		padding: 10px 12px;
		border-radius: 10px;
		border: 1px solid color-mix(in srgb, var(--text) 24%, transparent);
		background: transparent;
		color: var(--text);
		font-family: ui-monospace, 'JetBrains Mono', 'DejaVu Sans Mono', monospace;
		font-size: 14px;
		line-height: 1.5;
		white-space: pre;
		overflow: auto;
		outline: none;
	}
	.source:focus {
		border-color: color-mix(in srgb, var(--text) 70%, transparent);
	}
	.warn {
		margin: 0;
		font-size: 14px;
		color: var(--danger, #e5484d);
	}
	.body {
		min-height: 0;
		overflow: auto;
		display: flex;
		flex-direction: column;
		gap: 10px;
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
		border: 1px solid color-mix(in srgb, var(--text) 24%, transparent);
		border-radius: 20px;
		padding: 8px 13px;
		background: var(--neutral-container);
		color: var(--text);
		font: inherit;
		font-size: 14px;
		cursor: pointer;
	}
	.tools button:hover:not(:disabled) {
		background: color-mix(in srgb, var(--neutral-container) 82%, var(--text));
	}
	/* what can't be done now: dashed and plainer, its words still readable */
	.tools button:disabled {
		border-style: dashed;
		background: transparent;
		color: var(--muted);
		cursor: default;
	}
</style>
