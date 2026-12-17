<script lang="ts">
	import type { NoteId } from '$lib/data/ids';
	import type { NoteHeader } from '$lib/data/notes/Note';
	import type { Project } from '$lib/data/projects/Project';
	import type { Space } from '$lib/data/spaces/Space';
	import { listStyle, noteStats } from '$lib/logic/notes/NoteLanguage';
	import { isDiagram } from '$lib/logic/notes/diagrams';
	import { cardPreview, type DrawnBlock } from '$lib/logic/notes/preview';
	import Icon from '$lib/ui/components/Icon.svelte';
	import { noteHref } from '$lib/ui/navigation';
	import { spaceStyle } from '$lib/ui/theme/palettes';
	import { projectIconName } from '$lib/ui/projects/projectIcons';

	/**
	 * A note as one row of Notes' list (⋯ → Show as list, NoteRow.kt): what kind it is, the first line of its text in
	 * bold (a list's title), what comes after it on two lines at most, and where it is with its tags. Drawn from the same start of the text as its card,
	 * on the same colours.
	 */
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
		armed?: boolean;
		onopen?: (id: NoteId) => void;
	} = $props();

	function onclick(e: MouseEvent) {
		if (!onopen || e.button !== 0 || e.ctrlKey || e.metaKey || e.shiftKey || e.altKey) return;
		e.preventDefault();
		onopen(note.id);
	}

	const KIND_ICON = { note: 'noteDoc', list: 'lists', bookmark: 'bookmark', template: 'template' } as const;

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

	const preview = $derived(cardPreview(note));
	/**
	 * The row as two parts (NoteRow.kt, rowLines): the line in bold and what follows it. A note has no title over its
	 * text: its first block leads; a list has its title, a bookmark its page's. Both empty when nothing is written.
	 */
	const parts = $derived.by((): [lead: string, words: string] => {
		const b = preview.bookmark;
		if (b) {
			let site = '';
			try {
				site = new URL(b.url).hostname.replace(/^www\./, '');
			} catch {
				// a link that isn't one: its words alone
			}
			return [b.title, [site, b.description].filter((x) => x.trim() !== '').join(' · ')];
		}
		const lines = preview.blocks.map(line).filter((x): x is string => x != null && x.trim() !== '');
		if (note.type === 'list') return [note.title, lines.join('  ·  ')];
		return [lines[0] ?? '', lines.slice(1).join('  ·  ')];
	});
	const lead = $derived(parts[0]);
	const words = $derived(parts[1]);
	const progress = $derived.by(() => {
		if (note.type !== 'list' || listStyle(note.preview) !== 'Checks') return null;
		const st = noteStats(note.preview);
		return st.todos > 0 ? `${st.todos - st.todosOpen}/${st.todos}` : null;
	});
</script>

<!-- a note's name, never over its text, is what the row is called; a list's title is in the row -->
<a class="row" class:armed href={noteHref(note.id)} style={spaceStyle(space)} data-note={note.id} aria-label={note.type === 'list' ? undefined : note.title} {onclick}>
	<span class="kind" aria-hidden="true"><Icon name={KIND_ICON[note.type]} size={18} /></span>
	<span class="body">
		<span class="head">
			<!-- nothing written yet: its name, faint -->
			<span class="title" class:unwritten={lead.trim() === ''}>{lead.trim() === '' ? note.title : lead}</span>
			{#if note.archived}<Icon name="archive" size={14} label="Archived" />{:else if note.pinned}<Icon name="pin" size={14} label="Pinned" />{/if}
		</span>
		{#if words}<span class="words">{words}</span>{/if}
		{#if showSpace || project || note.tags.length > 0 || progress}
			<span class="foot">
				{#if showSpace || project}<span class="where"><span class="dot"></span>{showSpace ? (space?.name ?? '') : ''}{showSpace && project ? ' · ' : ''}{#if project}<span class="picon"><Icon name={projectIconName(project.icon)} size={13} /></span>{project.name}{/if}</span>{/if}
				{#if note.tags.length > 0}<span class="tags">{note.tags.map((t) => `#${t}`).join(' ')}</span>{/if}
				{#if progress}<span class="progress" aria-label={`${progress} ticked`}>{progress}</span>{/if}
			</span>
		{/if}
	</span>
</a>

<style>
	.row {
		display: flex;
		align-items: flex-start;
		gap: 12px;
		padding: 12px 14px 12px 12px;
		border-radius: 16px;
		text-decoration: none;
		background: var(--chip);
		color: var(--text);
		min-width: 0;
		transition: box-shadow 0.15s ease;
	}
	.row:hover {
		box-shadow: 0 0 0 1.5px color-mix(in srgb, var(--main) 38%, transparent);
	}
	.row.armed {
		box-shadow: 0 0 0 2.5px var(--main);
	}
	/* extra high colour: the space's soft gradient and its ink, as the cards (NoteCard) */
	:global(:root[data-colour='extra']) .row {
		background: linear-gradient(135deg, var(--tint), color-mix(in srgb, var(--tint) 40%, var(--tint-faint)));
		color: var(--ink);
	}
	.kind {
		width: 36px;
		height: 36px;
		flex: none;
		border-radius: 11px;
		display: grid;
		place-items: center;
		background: color-mix(in srgb, currentColor 9%, transparent);
		color: var(--ink);
	}
	.body {
		flex: 1;
		min-width: 0;
		display: flex;
		flex-direction: column;
		gap: 3px;
	}
	.head {
		display: flex;
		align-items: center;
		gap: 6px;
		min-width: 0;
	}
	.title {
		flex: 1;
		min-width: 0;
		font-size: 15px;
		line-height: 20px;
		font-weight: 700;
		overflow: hidden;
		text-overflow: ellipsis;
		white-space: nowrap;
	}
	.title.unwritten {
		opacity: 0.6;
	}
	.words {
		font-size: 13px;
		line-height: 18px;
		opacity: 0.85;
		overflow: hidden;
		display: -webkit-box;
		-webkit-box-orient: vertical;
		-webkit-line-clamp: 2;
		line-clamp: 2;
		overflow-wrap: anywhere;
	}
	.foot {
		display: flex;
		align-items: center;
		gap: 10px;
		padding-top: 3px;
		font-size: 12px;
		min-width: 0;
	}
	.where {
		display: flex;
		align-items: center;
		gap: 6px;
		color: var(--ink);
		font-weight: 500;
		white-space: nowrap;
		overflow: hidden;
		text-overflow: ellipsis;
		max-width: 50%;
	}
	.dot {
		width: 8px;
		height: 8px;
		flex: none;
		border-radius: 50%;
		background: var(--main);
	}
	.tags {
		flex: 1;
		min-width: 0;
		font-weight: 700;
		opacity: 0.8;
		overflow: hidden;
		text-overflow: ellipsis;
		white-space: nowrap;
	}
	.progress {
		margin-left: auto;
		font-weight: 500;
		opacity: 0.8;
	}
	.picon {
		display: inline-flex;
		vertical-align: -2px;
		margin-right: 3px;
	}
</style>
