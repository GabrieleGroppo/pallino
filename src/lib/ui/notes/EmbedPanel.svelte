<script lang="ts">
	import { tableMarkdown, tableOf, type Embed } from '$lib/logic/notes/liveMarkdown';
	import type { ColumnAlign } from '$lib/logic/notes/markdownBlocks';
	import Icon from '$lib/ui/components/Icon.svelte';

	/**
	 * The editor of a table drawn whole in Live (ui/notes/EmbedPanel.kt), coming down from the top of the note: its
	 * cells, rows and columns. Code, diagrams and formulas are written in the text, as in Obsidian (live.ts): unlike the
	 * phone, only a table comes here. Closing it (its tick, Esc, a click under it) keeps what was written ([ondone]: the
	 * new source, and the part's info as it was); [ondelete] takes the table away. Loaded when a table is opened.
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

	/** What the part holds now, as it is written in the note. */
	function result(): string {
		if (cells.length === 0) return embed.source;
		return tableMarkdown({ header: cells[0], aligns, rows: cells.slice(1) });
	}

	function done() {
		ondone(result(), embed.info);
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
			<button class="round" aria-label="Delete table" title="Delete" onclick={ondelete}><Icon name="trash" size={18} /></button>
			<button class="round strong" aria-label="Done" title="Done (Esc)" onclick={done}><Icon name="check" size={18} /></button>
		</div>
		<div class="body">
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
