<script lang="ts">
	import type { NoteId } from '$lib/data/ids';
	import type { NoteHeader } from '$lib/data/notes/Note';
	import type { Project } from '$lib/data/projects/Project';
	import type { Space } from '$lib/data/spaces/Space';
	import { isDiagram } from '$lib/logic/notes/diagrams';
	import { cardPreview, type DrawnBlock } from '$lib/logic/notes/preview';
	import SpaceIcon from '$lib/ui/spaces/SpaceIcon.svelte';
	import Icon from '$lib/ui/components/Icon.svelte';
	import { noteHref } from '$lib/ui/navigation';
	import { phone } from '$lib/ui/phone.svelte';
	import { spaceStyle } from '$lib/ui/theme/palettes';

	let {
		note,
		space,
		project,
		showSpace,
		showProject = true,
		date,
		armed = false,
		onopen
	}: {
		note: NoteHeader;
		space: Space | undefined;
		project: Project | undefined;
		showSpace: boolean;
		showProject?: boolean;
		date?: string;
		armed?: boolean;
		onopen?: (id: NoteId) => void;
	} = $props();

	function onclick(e: MouseEvent) {
		if (!onopen || e.button !== 0 || e.ctrlKey || e.metaKey || e.shiftKey || e.altKey) return;
		e.preventDefault();
		onopen(note.id);
	}

	const KIND_ICON = { note: 'noteDoc', template: 'template' } as const;

	/** A block said on one line (NoteRow.kt, blockLines): a to-do with its circle or tick, a picture or a formula in a word. */
	function line(b: DrawnBlock): string | null {
		const text = () => b.segs.map((x) => x.text).join('');
		switch (true) {
			case b.kind === 'Rule':
				return null;
			case isDiagram(b):
				return 'Diagram';
			case b.kind === 'Image':
				return 'Picture';
			case b.kind === 'Math':
				return 'Formula';
			case b.kind === 'Code':
				return (b.raw ?? '').split('\n').find((l) => l.trim() !== '')?.trim() ?? null;
			case b.kind === 'Todo':
				return (b.done ? '✓ ' : '○ ') + text();
			// a task in the note: its title, as its line keeps it
			case b.kind === 'Task':
				return `◯ ${b.raw ?? ''}`;
			case b.kind === 'Numbered':
				return `${b.marker} ${text()}`;
			case b.kind === 'Quote':
				return (b.lines ?? []).map((l) => l.map((x) => x.text).join('')).join(' ');
			case b.kind === 'Table' && !!b.table:
				return b.table!.header.map((c) => c.map((x) => x.text).join('')).join(' · ');
			default:
				return text();
		}
	}

	const words = $derived(cardPreview(note).blocks
		.map(line)
		.filter((text): text is string => !!text?.trim() && text.trim() !== note.title)
		.join(' · '));
	const location = $derived([showSpace ? space?.name : null, showProject ? project?.name : null].filter(Boolean).join(' / '));
</script>

<a class="row" class:armed href={noteHref(note.id)} style={spaceStyle(space)} data-note={note.id} aria-label={note.title} {onclick}>
	<span class="kind" aria-hidden="true"><Icon name={KIND_ICON[note.type]} size={18} /></span>
	<span class="body">
		<span class="head">
			<span class="title">{note.title}</span>
			{#if note.archived}<Icon name="archive" size={14} label="Archived" />{/if}
		</span>
		{#if words}<span class="words">{words}</span>{/if}
		{#if location || note.tags.length > 0 || (date && phone.current)}
			<span class="foot">
				{#if location}<span class="where">{#if showSpace && space}<SpaceIcon {space} size={13} />{/if}{location}</span>{/if}
				{#if note.tags.length > 0}<span class="tags">{note.tags.map((t) => `#${t}`).join(' ')}</span>{/if}
				{#if date && phone.current}<span class="date">{date}</span>{/if}
			</span>
		{/if}
	</span>
	{#if date && !phone.current}<span class="date">{date}</span>{/if}
</a>

<style>
	.row {
		display: flex;
		align-items: flex-start;
		gap: 12px;
		padding: 11px 8px;
		border-bottom: 1px solid var(--line);
		text-decoration: none;
		color: var(--text);
		min-width: 0;
		transition: background-color .15s ease;
	}
	.row:hover, .row.armed { background: var(--workspace-toolbar); }
	.row.armed { outline: 1px solid var(--outline); }
	.kind {
		width: 32px;
		height: 32px;
		flex: none;
		border-radius: 8px;
		display: grid;
		place-items: center;
		background: color-mix(in srgb, var(--main) 9%, var(--surface));
		color: color-mix(in srgb, var(--main) 75%, var(--text));
	}
	.body { flex: 1; min-width: 0; display: grid; gap: 3px; }
	.head, .foot { display: flex; align-items: center; gap: 7px; min-width: 0; }
	.head :global(svg) { flex: none; color: var(--faint); }
	.title, .words, .where, .tags { overflow: hidden; text-overflow: ellipsis; white-space: nowrap; }
	.title { font-size: 14px; font-weight: 640; }
	.words { font-size: 13px; color: var(--muted); }
	.foot, .date { font-size: 12px; color: var(--faint); }
	.where { flex: 0 1 auto; }
	.where :global(svg) { vertical-align: -2px; margin-right: 4px; }
	.tags { flex: 0 1 auto; }
	.date { flex: none; padding-top: 2px; white-space: nowrap; font-variant-numeric: tabular-nums; }
	/* a phone's (ui/notes/NoteRow.kt): a card for each, its first line, two of its text, and where and when under them */
	@media (max-width: 860px) {
		.row {
			padding: 12px 14px;
			border: 1px solid var(--line);
			border-radius: 16px;
			background: var(--workspace-toolbar);
		}
		.row:active { background: var(--chip); }
		.kind { display: none; }
		.body { gap: 4px; }
		.title { font-size: 15px; font-weight: 680; }
		.words {
			display: -webkit-box;
			-webkit-box-orient: vertical;
			-webkit-line-clamp: 2;
			line-clamp: 2;
			white-space: normal;
			overflow-wrap: anywhere;
		}
		.foot { gap: 10px; }
		.date { margin-left: auto; padding: 0; }
	}
</style>
