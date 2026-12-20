<script lang="ts">
	import type { NoteId } from '$lib/data/ids';
	import type { NoteHeader } from '$lib/data/notes/Note';
	import type { Project } from '$lib/data/projects/Project';
	import type { Space } from '$lib/data/spaces/Space';
	import SpaceIcon from '$lib/ui/spaces/SpaceIcon.svelte';
	import Icon from '$lib/ui/components/Icon.svelte';
	import { noteHref } from '$lib/ui/navigation';
	import { spaceStyle } from '$lib/ui/theme/palettes';
	import Inline from './Inline.svelte';
	import NoteDiagram from './NoteDiagram.svelte';
	import { formula } from './math';
	import { cardPreview, type DrawnBlock } from '$lib/logic/notes/preview';
	import { isDiagram } from '$lib/logic/notes/diagrams';
	import { calloutLook } from '$lib/logic/notes/callouts';
	import { projectIconName } from '$lib/ui/projects/projectIcons';

	let {
		note,
		space,
		project,
		showSpace,
		showProject = true,
		armed = false,
		onopen
	}: {
		note: NoteHeader;
		space: Space | undefined;
		project: Project | undefined;
		showSpace: boolean;
		showProject?: boolean;
		/** Its right-click menu is open. */
		armed?: boolean;
		onopen?: (id: NoteId) => void;
	} = $props();

	function onclick(e: MouseEvent) {
		// another tab or window (Ctrl, Shift) is the browser's
		if (!onopen || e.button !== 0 || e.ctrlKey || e.metaKey || e.shiftKey || e.altKey) return;
		e.preventDefault();
		onopen(note.id);
	}

	const preview = $derived(cardPreview(note));
	const location = $derived(showProject ? project : undefined);
	const blocks = $derived(preview.blocks.filter((block, index) =>
		index !== 0 || !/^H[123]$/.test(block.kind) || block.segs.map((segment) => segment.text).join('') !== note.title
	));
</script>

{#snippet code(b: DrawnBlock)}<code>{b.raw?.split('\n').slice(0, 3).join('\n')}</code>{/snippet}

<a
	class="card"
	class:armed
	href={noteHref(note.id)}
	style={spaceStyle(space)}
	data-note={note.id}
	aria-label={note.title}
	{onclick}
>
	<div class="card-title">
		<span class="file-icon"><Icon name={note.type === 'template' ? 'template' : 'noteDoc'} size={18} /></span>
		<span class="filename">{note.title}</span>
	</div>
	{#if blocks.length > 0}
		<div class="text">
			{#each blocks as b (b.line)}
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
		{#if showSpace || location}
			<div class="where">
				{#if showSpace || location}{#if space && showSpace}<SpaceIcon {space} size={14} />{/if}<span class="place">{showSpace ? (space?.name ?? '') : ''}{showSpace && location ? ' · ' : ''}{#if location}<span class="picon"><Icon name={projectIconName(location.icon)} size={13} /></span>{location.name}{/if}</span>{/if}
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
		background: var(--workspace-toolbar);
		color: var(--text);
		border: 1px solid var(--line);
		/* the colours of a diagram on it (NoteDiagrams.kt, cardDiagramLook) */
		--ground: var(--workspace-toolbar);
		--diagram-fill: color-mix(in srgb, var(--ink) 10%, var(--tint));
		--diagram-accent: var(--main);
		border-radius: 12px;
		padding: 13px 15px;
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
	.card-title {
		display: flex;
		align-items: center;
		gap: 8px;
	}
	.file-icon { display: flex; flex: none; color: color-mix(in srgb, var(--main) 75%, var(--text)); }
	.filename { flex: 1; min-width: 0; font-size: 14px; font-weight: 650; overflow-wrap: anywhere; }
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
	/*
	 * Low and high colour: a neutral chip with the page's text; the space's name and symbol keep its colour (Space.cardBg).
	 * Extra high: a soft gradient of the space's tint, with its ink (Space.cardBrush, Space.onCard).
	 */
	:global(:root:not([data-colour='extra'])) .card {
		background: var(--chip);
		color: var(--text);
		--ground: var(--chip);
		--diagram-fill: color-mix(in srgb, var(--text) 10%, var(--chip));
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
