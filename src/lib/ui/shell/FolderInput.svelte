<script lang="ts">
	import type { ProjectId, SpaceId } from '$lib/data/ids';
	import type { NoteHeader } from '$lib/data/notes/Note';
	import type { Space } from '$lib/data/spaces/Space';
	import { onMount } from 'svelte';
	import { goto } from '$app/navigation';
	import { shell } from '$lib/ui/context';
	import { ALL, noteHref, POMODORO_ENABLED, sectionHref, spacesHref, type Scope, type Section } from '$lib/ui/navigation';
	import SpaceIcon from '$lib/ui/spaces/SpaceIcon.svelte';
	import Icon from '$lib/ui/components/Icon.svelte';

	let {
		query = $bindable(),
		section = 'notes',
		scope = ALL,
		library,
		onclose,
		onsearch
	}: {
		query: string;
		section?: Section | 'home';
		scope?: Scope;
		library?: 'Archive' | 'Templates';
		onclose: () => void;
		onsearch: (words: string) => void;
	} = $props();
	const { app, vm } = shell();
	let field: HTMLInputElement;
	let active = $state(0);
	let notes = $state.raw<NoteHeader[]>([]);
	$effect(() => app.notes.observeNoteHeaders().subscribe((v) => (notes = v)));

	type PathOption = { path: string; href: string; space?: Space; icon?: string };
	type NoteLeaf = { space: SpaceId; project: ProjectId | null; projectIds: Set<ProjectId>; path: string; norm: string };

	const noteLeaves = $derived.by(() => {
		const leaves: NoteLeaf[] = [];
		for (const { space, projects } of vm.uiState.spaces) {
			const base = `~/notes/${space.name}/`;
			const projectIds = new Set(projects.map((p) => p.id));
			leaves.push({
				space: space.id,
				project: null,
				projectIds,
				path: base + 'Loose/',
				norm: `notes/${space.name}/loose`.toLowerCase()
			});
			for (const project of projects) {
				leaves.push({
					space: space.id,
					project: project.id,
					projectIds,
					path: base + project.name + '/',
					norm: `notes/${space.name}/${project.name}`.toLowerCase()
				});
			}
		}
		return leaves;
	});

	const currentNoteLeaf = $derived.by(() => {
		if (section !== 'notes' || !scope.space || (!scope.project && !scope.inbox)) return null;
		const targetProject = scope.project ?? null;
		return noteLeaves.find((leaf) => leaf.space === scope.space && leaf.project === targetProject) ?? null;
	});

	const options = $derived.by(() => {
		const folders: PathOption[] = [{ path: '~/', href: '/home' }];
		folders.push({ path: '~/spaces/', href: spacesHref() });
		for (const { space } of vm.uiState.spaces) {
			folders.push({ path: '~/spaces/' + space.name + '/', href: spacesHref(space.id), space });
		}
		if (POMODORO_ENABLED) folders.push({ path: '~/pomodoro/', href: '/pomodoro' });
		for (const place of ['profile', 'trash']) {
			folders.push({ path: `~/${place}/`, href: '/' + place });
		}
		for (const sec of ['tasks', 'notes'] as const) {
			const root = `~/${sec}/`;
			folders.push({ path: root, href: sectionHref(sec) });
			for (const { space, projects } of vm.uiState.spaces) {
				const path = root + space.name + '/';
				const sc = { space: space.id, project: null };
				folders.push({ path, space, href: sectionHref(sec, sc) });
				folders.push({ path: path + 'Loose/', href: sectionHref(sec, { ...sc, inbox: true }) });
				for (const project of projects) {
					folders.push({ path: path + project.name + '/', href: sectionHref(sec, { ...sc, project: project.id }) });
				}
			}
		}
		return folders;
	});

	function notesInLeaf(leaf: NoteLeaf, filter: string): PathOption[] {
		const lib = leaf === currentNoteLeaf ? library : undefined;
		const needle = filter.toLowerCase();
		return notes
			.filter((n) => {
				if (n.space !== leaf.space) return false;
				if (lib === 'Templates') {
					if (n.type !== 'template') return false;
				} else if (lib === 'Archive') {
					if (n.type !== 'note' || !n.archived) return false;
				} else if (n.type !== 'note' || n.archived) {
					return false;
				}
				const inLeaf = leaf.project == null ? n.projectId == null || !leaf.projectIds.has(n.projectId) : n.projectId === leaf.project;
				if (!inLeaf) return false;
				return (n.title || 'Untitled').toLowerCase().includes(needle);
			})
			.sort((a, b) => (a.title || 'Untitled').localeCompare(b.title || 'Untitled'))
			.map((n) => ({
				path: leaf.path + (n.title || 'Untitled'),
				href: noteHref(n.id),
				icon: n.type === 'template' ? 'template' : 'noteDoc'
			}));
	}

	const matches = $derived.by(() => {
		const raw = query.trim();
		const isPath = raw.startsWith('~') || raw.startsWith('/') || raw.includes('/');
		const q = raw.toLowerCase().replace(/^~?\//, '').replace(/^task(?=\/|$)/, 'tasks').replace(/\/$/, '');
		if (q === '~') return options.slice(0, 1);
		const exact = '~/' + (q ? q + '/' : '');
		const folderMatches = options
			.filter(({ path }) => path.toLowerCase().includes(q))
			.sort((a, b) => Number(b.path.toLowerCase() === exact) - Number(a.path.toLowerCase() === exact)
				|| a.path.split('/').length - b.path.split('/').length);
		let noteMatches: PathOption[] = [];
		if (isPath) {
			const leaf = noteLeaves.find((l) => q === l.norm || q.startsWith(l.norm + '/'));
			if (leaf) noteMatches = notesInLeaf(leaf, q === leaf.norm ? '' : q.slice(leaf.norm.length + 1));
		} else if (q && currentNoteLeaf) {
			noteMatches = notesInLeaf(currentNoteLeaf, q);
		}
		return [...folderMatches, ...noteMatches].slice(0, 30);
	});

	const selected = $derived(matches.length ? Math.min(active, matches.length - 1) : 0);

	onMount(() => {
		field.focus({ preventScroll: true });
		field.select();
	});

	function choose(href: string) {
		onclose();
		void goto(href);
	}

	function keydown(event: KeyboardEvent) {
		if (event.isComposing) return;
		if (event.key === 'Enter' && matches[selected]) {
			event.preventDefault();
			choose(matches[selected].href);
		} else if (matches.length && (event.key === 'ArrowDown' || event.key === 'ArrowUp')) {
			event.preventDefault();
			active = (selected + (event.key === 'ArrowDown' ? 1 : -1) + matches.length) % matches.length;
			document.getElementById('folder-' + active)?.scrollIntoView({ block: 'nearest' });
		}
	}
</script>

<input bind:this={field} value={query} aria-label="Folder path" role="combobox" aria-controls="folder-options"
	aria-autocomplete="list" aria-expanded="true" aria-activedescendant={matches[selected] ? 'folder-' + selected : undefined}
	autocomplete="off" autocapitalize="off" spellcheck="false" oninput={(e) => {
		active = 0;
		const value = e.currentTarget.value;
		if (value.startsWith('>')) onsearch(value.slice(1).trimStart());
		else query = value;
	}}
	onkeydown={keydown} />
<div class="suggestions" id="folder-options" role="listbox" aria-label="Matching folders">
	{#each matches as match, index (match.href)}
		<button role="option" tabindex="-1" aria-selected={selected === index} id={'folder-' + index}
			onmousedown={(e) => e.preventDefault()} onclick={() => choose(match.href)}>
			{#if match.space}
				<SpaceIcon space={match.space} size={17} />
			{:else}
				<Icon name={match.icon ?? (match.href === '/home' ? 'home' : 'folder')} size={17} />
			{/if}
			<span>{match.path}</span>
		</button>
	{:else}
		<p>No matching folders</p>
	{/each}
</div>

<style>
	input {
		width: 100%; height: 100%; min-width: 0; padding: 0 12px; background: transparent;
		font: 14px var(--code-font); color: var(--text); border: 0; outline: none;
	}
	button {
		display: flex; align-items: center; gap: 10px; width: 100%; padding: 10px;
		font: 13px var(--code-font); text-align: left; color: var(--text); overflow-wrap: anywhere;
		background: transparent; border: 0; border-radius: 6px;
	}
	button :global(svg) { flex: none; color: var(--muted); }
	button[aria-selected=true], button:hover { background: var(--chip); }
	p { color: var(--muted); padding-inline: 10px; font-size: 13px; }
	@media (max-width: 860px) {
		input { font-size: 16px; }
	}
</style>
