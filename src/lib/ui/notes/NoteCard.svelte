<script lang="ts">
	import type { NoteHeader } from '$lib/data/notes/Note';
	import type { Project } from '$lib/data/projects/Project';
	import type { Space } from '$lib/data/spaces/Space';
	import Icon from '$lib/ui/components/Icon.svelte';
	import { noteHref } from '$lib/ui/navigation';
	import { spaceStyle } from '$lib/ui/theme/palettes';
	import Inline from './Inline.svelte';
	import { formula } from './math';
	import { cardPreview } from '$lib/logic/notes/preview';
	import { calloutLook } from '$lib/logic/notes/callouts';
	import { listStyle, noteStats } from '$lib/logic/notes/NoteLanguage';

	let { note, space, project, showSpace }: { note: NoteHeader; space: Space | undefined; project: Project | undefined; showSpace: boolean } = $props();

	const preview = $derived(cardPreview(note));
	/** A list with ticks: how many are ticked, of how many (NoteViews.kt). A list's header has its whole text. */
	const progress = $derived.by(() => {
		if (note.type !== 'list' || listStyle(note.preview) !== 'Checks') return null;
		const st = noteStats(note.preview);
		return st.todos > 0 ? `${st.todos - st.todosOpen}/${st.todos}` : null;
	});
	let host = $derived(preview.bookmark ? new URL(preview.bookmark.url).hostname.replace(/^www\./, '') : '');
</script>

<a class="card" href={noteHref(note.id)} style={spaceStyle(space)} data-note={note.id}>
	<div class="head">
		<span class="title">
			{#if note.type === 'bookmark'}<Icon name="bookmark" size={18} />{:else if note.type === 'list'}<Icon name="lists" size={18} />{/if}
			{note.title}
		</span>
		{#if note.pinned}<Icon name="pin" size={18} label="Pinned" />{/if}
	</div>
	<div class="rule"></div>
	{#if preview.bookmark}
		{#if preview.bookmark.imageUrl}
			<img src={preview.bookmark.imageUrl} alt="" loading="lazy" referrerpolicy="no-referrer" />
		{/if}
		<div class="site"><Icon name="link" size={14} />{host}</div>
		{#if preview.bookmark.description}<div class="text">{preview.bookmark.description}</div>{/if}
	{/if}
	{#if preview.blocks.length > 0}
		<div class="text">
			{#each preview.blocks as b (b.line)}
				<div class="line" class:done={b.done} class:heading={b.kind === 'H1' || b.kind === 'H2' || b.kind === 'H3'} style:padding-left={`${b.level * 14}px`}>
					{#if b.kind === 'Bullet'}•&nbsp;{:else if b.kind === 'Todo'}{b.done ? '☑' : '☐'}&nbsp;{:else if b.kind === 'Numbered'}{b.marker}&nbsp;{/if}
					{#if b.kind === 'Code'}<code>{b.raw?.split('\n').slice(0, 3).join('\n')}</code>
					{:else if b.kind === 'Math'}<span class="formula" use:formula={b.raw ?? ''}><code>{b.raw?.split('\n').slice(0, 3).join('\n')}</code></span>
					{:else if b.kind === 'Quote'}<span class="quote {b.callout ? `callout tone-${calloutLook(b.callout.kind).tone}` : ''}"
							>{#if b.callout}<b><Inline segs={b.title ?? []} />:</b>{' '}{/if}{#each b.lines ?? [] as l, i (i)}<Inline segs={l} />{' '}{/each}</span
						>
					{:else if b.kind === 'Table' && b.table}<span class="rows"
							>{#each [b.table.header, ...b.table.rows].slice(0, 3) as r, ri (ri)}<span class="row" class:heading={ri === 0}
									>{#each r as c, ci (ci)}{#if ci > 0}{' · '}{/if}<Inline segs={c} />{/each}</span
								>{/each}</span
						>
					{:else if b.kind === 'Rule'}<span class="hr"></span>
					{:else if b.kind === 'Image'}<span class="pic"><Icon name="fill" size={14} />{b.segs.map((x) => x.text).join('') || 'Picture'}</span>
					{:else}<Inline segs={b.segs} />{/if}
				</div>
			{/each}
		</div>
	{/if}
	<div class="foot">
		{#if showSpace || project}<span class="dot"></span>{showSpace ? (space?.name ?? '') : ''}{showSpace && project ? ' · ' : ''}{project?.name ?? ''}{/if}
		{#each note.tags as t (t)}<span class="chip">#{t}</span>{/each}
		{#if progress}<span class="progress" aria-label={`${progress} ticked`}>{progress}</span>{/if}
	</div>
</a>

<style>
	.pic {
		display: inline-flex;
		align-items: center;
		gap: 6px;
		opacity: 0.8;
	}
	.card {
		text-decoration: none;
		background: var(--tint);
		color: var(--ink);
		border-radius: 24px;
		padding: 18px 20px;
		display: flex;
		flex-direction: column;
		gap: 10px;
		min-width: 0;
		transition: transform 0.12s ease;
	}
	.card:hover {
		box-shadow: 0 0 0 2px color-mix(in srgb, var(--main) 40%, transparent);
	}
	.head {
		display: flex;
		justify-content: space-between;
		gap: 8px;
	}
	.title {
		font-size: 19px;
		font-weight: 700;
		display: flex;
		gap: 6px;
		align-items: flex-start;
		overflow-wrap: anywhere;
	}
	.title :global(.ico) {
		margin-top: 3px;
	}
	.rule {
		height: 1.5px;
		background: color-mix(in srgb, var(--main) 22%, var(--tint));
	}
	.text {
		font-size: 15px;
		line-height: 1.45;
		overflow-wrap: anywhere;
	}
	.line.done {
		text-decoration: line-through;
		opacity: 0.85;
	}
	.line.heading {
		font-weight: 700;
	}
	/* a quote's bar; a callout's in its kind's colour, with its title (NoteViews.kt) */
	.quote {
		display: block;
		border-left: 2px solid color-mix(in srgb, currentColor 45%, transparent);
		padding-left: 6px;
	}
	.quote.callout {
		border-left-color: var(--c-accent);
	}
	/* a table's first rows, their cells separated by " · " */
	.rows {
		display: flex;
		flex-direction: column;
	}
	.row.heading {
		font-weight: 700;
	}
	code {
		font-family: ui-monospace, monospace;
		font-size: 13px;
		white-space: pre-wrap;
	}
	/* a formula drawn small, cut at the card's side (NoteMath.kt CardFormula); as written until then */
	.formula {
		display: block;
		overflow: hidden;
	}
	.formula:global(.drawn) > code {
		display: none;
	}
	.formula :global(.katex-display),
	.formula :global(.katex-display > .katex) {
		margin: 0;
		text-align: left;
	}
	.formula :global(.katex) {
		font-size: 1.05em;
	}
	.hr {
		display: block;
		height: 1px;
		background: currentColor;
		opacity: 0.25;
		margin: 6px 0;
	}
	img {
		width: 100%;
		max-height: 140px;
		object-fit: cover;
		border-radius: 14px;
	}
	.site {
		display: flex;
		align-items: center;
		gap: 6px;
		font-size: 13px;
		opacity: 0.8;
	}
	.foot {
		display: flex;
		flex-wrap: wrap;
		align-items: center;
		gap: 8px;
		font-size: 14px;
		font-weight: 500;
	}
	.foot:empty {
		display: none;
	}
	.dot {
		width: 8px;
		height: 8px;
		border-radius: 50%;
		background: var(--main);
	}
	.chip {
		font-weight: 400;
		opacity: 0.8;
	}
	.progress {
		margin-left: auto;
		opacity: 0.8;
	}
	/* low colour: a neutral chip with the page's text; the space's name and dot keep its colour (Space.cardBg) */
	:global(:root[data-colour='low']) .card {
		background: var(--chip);
		color: var(--text);
	}
	:global(:root[data-colour='low']) .rule {
		background: color-mix(in srgb, var(--text) 18%, transparent);
	}
	:global(:root[data-colour='low']) .foot {
		color: var(--ink);
	}
	:global(:root[data-colour='low']) .chip {
		color: var(--text);
	}
</style>
