<script lang="ts">
	import type { NoteHeader } from '$lib/data/notes/Note';
	import type { Project } from '$lib/data/projects/Project';
	import type { Space } from '$lib/data/spaces/Space';
	import { projectSlug } from '$lib/logic/tasks/TaskLanguage';
	import type { LocalDate } from '$lib/logic/time';
	import { noteHref } from '$lib/ui/navigation';
	import SpaceIcon from '$lib/ui/spaces/SpaceIcon.svelte';
	import { spaceStyle } from '$lib/ui/theme/palettes';
	import { noteLines } from './noteLines';

	/** A note in a list: its space, its first line, its to-dos and projects, and one line of what follows. */
	let {
		note,
		space,
		projects = [],
		today,
		selected = false,
		onpick
	}: {
		note: NoteHeader;
		space: Space | null | undefined;
		/** The ones to say: none where the list says it. */
		projects?: Project[];
		today: LocalDate;
		selected?: boolean;
		/** A click opens it in the page, which knows how; without it, the link does. */
		onpick?: (e: MouseEvent) => void;
	} = $props();

	const lines = $derived(noteLines(note, today));
</script>

<a class="row" class:selected href={noteHref(note.id)} style={space ? spaceStyle(space) : undefined} data-note={note.id} aria-current={selected ? 'page' : undefined} onclick={onpick}>
	{#if space}<span class="mark" role="img" aria-label={space.name}><SpaceIcon {space} size={14} /></span>{/if}
	<span class="words">
		<span class="head">
			<span class="title">{lines.title}</span>
			{#if note.todoTotal > 0}<small aria-label={`${note.todoDone} of ${note.todoTotal} done`}>{note.todoDone}/{note.todoTotal}</small>{/if}
			{#each projects as p (p.id)}<small class="project">#{projectSlug(p.name)}</small>{/each}
		</span>
		{#if lines.text}<span class="text">{lines.text}</span>{/if}
	</span>
</a>

<style>
	.row {
		padding: 9px 10px;
		border-radius: 10px;
		color: var(--text);
		text-decoration: none;
		display: flex;
		align-items: flex-start;
		gap: 12px;
	}
	.row:hover {
		background: var(--chip);
	}
	.row.selected {
		background: var(--tint);
	}
	.mark {
		flex: none;
		display: grid;
		margin-top: 4px;
	}
	.words {
		flex: 1;
		min-width: 0;
		display: flex;
		flex-direction: column;
	}
	.head {
		display: flex;
		align-items: baseline;
		gap: 9px;
		min-width: 0;
	}
	.title {
		flex: 0 1 auto;
		min-width: 0;
		font-size: 15.5px;
		line-height: 22px;
		font-weight: 600;
	}
	.title,
	.text,
	.project {
		overflow: hidden;
		text-overflow: ellipsis;
		white-space: nowrap;
	}
	small {
		flex: none;
		font-size: 13px;
		color: var(--muted);
		font-variant-numeric: tabular-nums;
	}
	.project {
		flex: 0 1 auto;
		min-width: 24px;
		color: var(--ink);
	}
	.text {
		font-size: 14px;
		line-height: 20px;
		color: var(--muted);
	}
	@media (max-width: 860px) {
		.row {
			padding: 11px 10px;
		}
		.title {
			font-size: 16px;
		}
		.text {
			font-size: 14.5px;
		}
	}
</style>
