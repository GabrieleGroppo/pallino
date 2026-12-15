<script lang="ts">
	import type { NoteId } from '$lib/data/ids';
	import type { NoteHeader } from '$lib/data/notes/Note';
	import type { Project } from '$lib/data/projects/Project';
	import type { Space } from '$lib/data/spaces/Space';
	import Icon from '$lib/ui/components/Icon.svelte';
	import { noteHref } from '$lib/ui/navigation';
	import { spaceStyle } from '$lib/ui/theme/palettes';
	import Inline from './Inline.svelte';
	import NoteDiagram from './NoteDiagram.svelte';
	import { formula } from './math';
	import { cardPreview, type DrawnBlock } from '$lib/logic/notes/preview';
	import { isDiagram } from '$lib/logic/notes/diagrams';
	import { calloutLook } from '$lib/logic/notes/callouts';
	import { listStyle, noteStats } from '$lib/logic/notes/NoteLanguage';
	import { projectIconName } from '$lib/ui/projects/projectIcons';

	let {
		note,
		space,
		project,
		showSpace,
		armed = false,
		onopen
	}: {
		note: NoteHeader;
		space: Space | undefined;
		project: Project | undefined;
		showSpace: boolean;
		/** Its right-click menu is open. */
		armed?: boolean;
		/** Opens it over the list, instead of at its address. */
		onopen?: (id: NoteId) => void;
	} = $props();

	function onclick(e: MouseEvent) {
		// another tab or window (Ctrl, Shift) is the browser's
		if (!onopen || e.button !== 0 || e.ctrlKey || e.metaKey || e.shiftKey || e.altKey) return;
		e.preventDefault();
		onopen(note.id);
	}

	const preview = $derived(cardPreview(note));
	/** A list with ticks: how many are ticked, of how many (NoteViews.kt). A list's header has its whole text. */
	const progress = $derived.by(() => {
		if (note.type !== 'list' || listStyle(note.preview) !== 'Checks') return null;
		const st = noteStats(note.preview);
		return st.todos > 0 ? `${st.todos - st.todosOpen}/${st.todos}` : null;
	});
	/** A title over the text: a list's, and a bookmark's page. */
	const titled = $derived(note.type === 'list' || preview.bookmark != null);
	let host = $derived(preview.bookmark ? new URL(preview.bookmark.url).hostname.replace(/^www\./, '') : '');
</script>

{#snippet code(b: DrawnBlock)}<code>{b.raw?.split('\n').slice(0, 3).join('\n')}</code>{/snippet}

<!--
	No title over a note's text (NoteViews.kt, since the phone's 0.20): its first heading leads, a little bigger; its name
	is what the card is called. A list has its title over its items, which alone don't say what it is; a bookmark its
	page's.
-->
<a
	class="card"
	class:armed
	class:pinned={note.pinned}
	href={noteHref(note.id)}
	style={spaceStyle(space)}
	data-note={note.id}
	aria-label={titled ? undefined : note.title}
	{onclick}
>
	{#if titled}
		<div class="head">
			<span class="title">
				{#if note.type === 'bookmark'}<Icon name="bookmark" size={18} />{:else}<Icon name="lists" size={18} />{/if}
				{preview.bookmark?.title || note.title}
			</span>
		</div>
		{#if note.type === 'list'}<div class="rule"></div>{/if}
	{/if}
	{#if note.pinned}<span class="pin"><Icon name="pin" size={18} label="Pinned" /></span>{/if}
	{#if !titled && preview.blocks.length === 0}
		<!-- nothing written yet: its name, faint, so the card isn't blank -->
		<div class="text unwritten">{note.title}</div>
	{/if}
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
				<div
					class="line"
					class:todo={b.kind === 'Todo' || b.kind === 'Task'}
					class:done={b.done}
					class:heading={b.kind === 'H1' || b.kind === 'H2' || b.kind === 'H3'}
					class:lead={b.kind === 'H1'}
					style:padding-left={`${b.level * 14}px`}
				>
					{#if b.kind === 'Bullet'}•&nbsp;{:else if b.kind === 'Todo'}<span class="box" class:ticked={b.done}></span>{:else if b.kind === 'Task'}<span class="box round"></span>{:else if b.kind === 'Numbered'}{b.marker}&nbsp;{/if}
					{#if isDiagram(b)}<NoteDiagram card source={b.raw ?? ''}>{@render code(b)}</NoteDiagram>
					{:else if b.kind === 'Code'}{@render code(b)}
					{:else if b.kind === 'Math'}<span class="formula" use:formula={b.raw ?? ''}>{@render code(b)}</span>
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
		{#if note.tags.length > 0}
			<div class="tags">{#each note.tags as t (t)}<span class="chip">#{t}</span>{/each}</div>
		{/if}
		{#if showSpace || project || progress}
			<div class="where">
				{#if showSpace || project}<span class="dot"></span><span class="place">{showSpace ? (space?.name ?? '') : ''}{showSpace && project ? ' · ' : ''}{#if project}<span class="picon"><Icon name={projectIconName(project.icon)} size={13} /></span>{project.name}{/if}</span>{/if}
				{#if progress}<span class="progress" aria-label={`${progress} ticked`}>{progress}</span>{/if}
			</div>
		{/if}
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
		position: relative;
		text-decoration: none;
		background: var(--tint);
		color: var(--ink);
		/* the colours of a diagram on it (NoteDiagrams.kt, cardDiagramLook) */
		--ground: var(--tint);
		--diagram-fill: color-mix(in srgb, var(--ink) 10%, var(--tint));
		--diagram-accent: var(--main);
		border-radius: 20px;
		padding: 16px 18px 15px;
		display: flex;
		flex-direction: column;
		gap: 9px;
		min-width: 0;
		transition:
			box-shadow 0.15s ease,
			transform 0.15s ease;
	}
	.card:hover {
		box-shadow:
			0 0 0 1.5px color-mix(in srgb, var(--main) 38%, transparent),
			0 6px 18px color-mix(in srgb, var(--main) 16%, transparent);
		transform: translateY(-1px);
	}
	/* the note a menu is of: a ring drawn as the menu opens, there while it is (less motion: app.css) */
	.card.armed {
		box-shadow:
			0 0 0 2.5px var(--main),
			0 6px 18px color-mix(in srgb, var(--main) 22%, transparent);
		transform: translateY(-1px);
		animation: armed 0.28s ease-out;
	}
	@keyframes armed {
		from {
			box-shadow:
				0 0 0 9px color-mix(in srgb, var(--main) 30%, transparent),
				0 0 0 0 transparent;
			transform: scale(0.97);
		}
	}
	.head {
		display: flex;
		justify-content: space-between;
		gap: 8px;
	}
	.head > :global(.ico) {
		margin-top: 2px;
	}
	.title {
		font-size: 16px;
		line-height: 1.35;
		font-weight: 700;
		display: flex;
		gap: 7px;
		align-items: flex-start;
		min-width: 0;
		overflow-wrap: anywhere;
	}
	.title :global(.ico) {
		margin-top: 2px;
	}
	.rule {
		height: 1px;
		flex: none;
		background: color-mix(in srgb, var(--main) 24%, var(--tint));
	}
	.text {
		display: flex;
		flex-direction: column;
		gap: 2px;
		font-size: 14px;
		line-height: 1.45;
		overflow-wrap: anywhere;
	}
	.line.todo {
		display: flex;
		gap: 8px;
	}
	/* a to-do's box, drawn: the character is an emoji in some fonts */
	.box {
		width: 14px;
		height: 14px;
		margin-top: 3px;
		border: 1.75px solid currentColor;
		border-radius: 4px;
		flex: none;
	}
	.box.ticked {
		background: currentColor;
	}
	/* a task in the note: round, as a task's box is */
	.box.round {
		border-radius: 50%;
	}
	.line.done {
		text-decoration: line-through;
	}
	.line.heading {
		font-weight: 700;
	}
	/* a first-level heading as big as a list's title: it is what leads a note */
	.line.lead {
		font-size: 16px;
		line-height: 1.35;
	}
	.unwritten {
		opacity: 0.6;
	}
	.pin {
		position: absolute;
		top: 15px;
		right: 14px;
		display: flex;
	}
	/* the pin's room, on the first line */
	.pinned > .head,
	.pinned > .unwritten,
	.pinned > .text > .line:first-child {
		padding-right: 22px;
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
		font-family: var(--code-font);
		font-variant-ligatures: none;
		font-size: 12.5px;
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
		border-radius: 12px;
	}
	.site {
		display: flex;
		align-items: center;
		gap: 6px;
		font-size: 13px;
		opacity: 0.8;
		min-width: 0;
	}
	/* at the card's end, whatever the height its row gives it */
	.foot {
		margin-top: auto;
		padding-top: 4px;
		display: flex;
		flex-direction: column;
		gap: 10px;
	}
	.foot:empty {
		display: none;
	}
	.tags {
		display: flex;
		flex-wrap: wrap;
		gap: 5px;
	}
	.chip {
		font-size: 12.5px;
		font-weight: 700;
		padding: 2px 8px;
		border-radius: 8px;
		background: color-mix(in srgb, var(--surface) 60%, transparent);
	}
	.where {
		display: flex;
		align-items: center;
		gap: 8px;
		font-size: 13px;
		font-weight: 500;
		min-width: 0;
	}
	.place {
		min-width: 0;
		overflow: hidden;
		text-overflow: ellipsis;
		white-space: nowrap;
	}
	.dot {
		width: 8px;
		height: 8px;
		border-radius: 50%;
		background: var(--main);
		flex: none;
	}
	.progress {
		margin-left: auto;
		opacity: 0.8;
	}
	/*
	 * Low and high colour: a neutral chip with the page's text; the space's name and dot keep its colour (Space.cardBg).
	 * Extra high: a soft gradient of the space's tint, with its ink (Space.cardBrush, Space.onCard).
	 */
	:global(:root:not([data-colour='extra'])) .card {
		background: var(--chip);
		color: var(--text);
		--ground: var(--chip);
		--diagram-fill: color-mix(in srgb, var(--text) 10%, var(--chip));
	}
	:global(:root:not([data-colour='extra'])) .rule {
		background: color-mix(in srgb, var(--text) 18%, transparent);
	}
	:global(:root:not([data-colour='extra'])) .where {
		color: var(--ink);
	}
	:global(:root:not([data-colour='extra'])) .chip {
		color: var(--text);
	}
	:global(:root[data-colour='extra']) .card {
		background: linear-gradient(135deg, var(--tint), color-mix(in srgb, var(--tint) 40%, var(--tint-faint)));
	}
	@media (max-width: 860px) {
		.card {
			padding: 14px 14px 13px;
			border-radius: 18px;
		}
		.card:hover {
			box-shadow: none;
			transform: none;
		}
		.card:active {
			transform: scale(0.985);
		}
		.title,
		.line.lead {
			font-size: 15px;
		}
		.text {
			font-size: 13px;
		}
		.box {
			width: 13px;
			height: 13px;
			margin-top: 2.5px;
		}
	}
	/* with a finger, a long press is the card's menu (longPress): not the browser's callout, nor words selected */
	@media (pointer: coarse) {
		.card {
			-webkit-touch-callout: none;
			-webkit-user-select: none;
			user-select: none;
			-webkit-user-drag: none;
		}
	}
	.picon {
		display: inline-flex;
		vertical-align: -2px;
		margin-right: 3px;
	}
</style>
