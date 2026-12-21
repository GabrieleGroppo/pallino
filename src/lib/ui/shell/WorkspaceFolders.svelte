<script lang="ts">
	import { page } from '$app/state';
	import Icon from '$lib/ui/components/Icon.svelte';
	import { shell } from '$lib/ui/context';
	import { ALL, keptView, sectionHref, spacesHref, type Scope, type Section } from '$lib/ui/navigation';
	import { projectIconName } from '$lib/ui/projects/projectIcons';
	import { spaceStyle } from '$lib/ui/theme/palettes';
	import FolderGlyph from './FolderGlyph.svelte';

	let { section, scope = ALL }: { section: Section | 'home'; scope?: Scope } = $props();
	const { vm } = shell();
	const ui = $derived(vm.uiState);

	const entries = $derived.by(() => {
		if (section === 'home') {
			return [
				{ id: 'tasks', name: 'Tasks', icon: 'tasks', href: '/tasks', count: ui.counts.tasks, style: '--main:#477bb9' },
				{ id: 'notes', name: 'Notes', icon: 'notes', href: '/notes', count: ui.counts.notes, style: '--main:#c77c29' },
				{ id: 'spaces', name: 'Spaces', icon: 'layers', href: spacesHref(), count: ui.spaces.length, style: '--main:#438776' }
			];
		}
		if (scope.inbox || scope.project) return [];
		const extra = keptView(page.url);
		if (!scope.space) {
			return ui.spaces.map(({ space, counts }) => ({
				id: space.id, name: space.name, space, icon: '', count: counts[section], style: spaceStyle(space),
				href: sectionHref(section, { space: space.id, project: null }, extra)
			}));
		}
		const row = ui.spaces.find(({ space }) => space.id === scope.space);
		if (!row) return [];
		const style = spaceStyle(row.space);
		return [
			{ id: 'inbox', name: 'Loose', icon: 'inbox', count: row.inbox, style,
				href: sectionHref(section, { ...scope, inbox: true }, extra) },
			...row.projects.map(({ id, name, icon, count }) => ({
				id, name, icon: projectIconName(icon), count, style,
				href: sectionHref(section, { space: row.space.id, project: id }, extra)
			}))
		];
	});
</script>

{#if entries.length}
	<nav class="folders" class:root={section === 'home'} class:strip={section === 'tasks'}
		aria-label={section === 'home' ? 'Folders' : scope.space ? 'Project folders' : 'Space folders'}>
		{#each entries as entry (entry.id)}
			{@const tasks = section === 'tasks' || entry.id === 'tasks'}
			<a href={entry.href} style={entry.style} data-folder={entry.id} title={entry.name}>
				<FolderGlyph space={'space' in entry ? entry.space : undefined} icon={entry.icon} />
				<span class="label">
					<strong>{entry.name}</strong>
					<small>{entry.count} <span class="unit">{entry.id === 'spaces' ? (entry.count === 1 ? 'space' : 'spaces') : tasks ? (entry.count === 1 ? 'open task' : 'open tasks') : (entry.count === 1 ? 'note' : 'notes')}</span></small>
				</span>
				<span class="next"><Icon name="chevronRight" size={16} /></span>
			</a>
		{/each}
	</nav>
{/if}

<style>
	.folders {
		--glyph: 46px;
		display: grid;
		grid-template-columns: repeat(auto-fill, minmax(min(100%, 270px), 1fr));
		gap: 12px;
	}
	.root { --glyph: 60px; grid-template-columns: repeat(3, minmax(0, 1fr)); margin-top: 28px; gap: 16px; }
	.strip {
		--glyph: 39px;
		display: flex;
		gap: 10px;
		padding-block: 3px;
		margin-top: 12px;
		overflow-x: auto;
		scrollbar-width: thin;
	}
	a {
		display: flex;
		align-items: center;
		min-width: 0;
		gap: 14px;
		padding: 16px;
		border: 1px solid var(--line);
		border-radius: 12px;
		text-decoration: none;
		color: var(--text);
		background: var(--workspace-toolbar);
	}
	.root a { padding: 21px; gap: 19px; }
	.strip a { flex: 1 0 196px; max-width: 360px; padding: 11px 14px; }
	a:hover, a:focus-visible {
		border-color: color-mix(in srgb, var(--main) 30%, var(--line));
		background: color-mix(in srgb, var(--main) 6%, var(--surface));
	}
	.label { display: grid; min-width: 0; gap: 3px; flex: 1; }
	strong { font-size: 15px; font-weight: 630; overflow: hidden; white-space: nowrap; text-overflow: ellipsis; }
	.root strong { font-size: 19px; letter-spacing: -.025em; }
	small { color: var(--muted); font-size: 12px; }
	.next { display: flex; color: var(--faint); }
	@media (max-width: 940px) {
		.root { --glyph: 41px; }
		.root a { padding: 14px; gap: 11px; }
		.root .next { display: none; }
	}
	/*
	 * A phone (ui/workspace): over the tasks a low row of folders under a finger, each with how many it has; in Notes, where
	 * they are the page, one under the other, as wide as it.
	 */
	@media (max-width: 860px) {
		.folders { --glyph: 34px; gap: 8px; }
		a {
			min-height: 60px;
			padding: 10px 14px;
			gap: 13px;
			border-color: color-mix(in srgb, var(--main) 18%, var(--line));
			background: color-mix(in srgb, var(--main) 6%, var(--surface));
		}
		a:active { background: color-mix(in srgb, var(--main) 12%, var(--surface)); }
		.label { gap: 2px; }
		strong { font-size: 15px; }
		.strip {
			--glyph: 20px;
			margin: 0 calc(-1 * var(--workspace-gutter));
			padding: 12px var(--workspace-gutter) 4px;
			scrollbar-width: none;
		}
		.strip a {
			position: relative;
			flex: none;
			min-height: 40px;
			gap: 9px;
			padding: 0 12px;
			border: 0;
			border-radius: 10px;
			background: color-mix(in srgb, var(--main) 10%, var(--surface));
		}
		.strip a:active { background: color-mix(in srgb, var(--main) 18%, var(--surface)); }
		.strip .label { display: flex; align-items: baseline; gap: 7px; }
		.strip strong { color: var(--ink, var(--text)); font-size: 14px; }
		.strip small { font-size: 13px; }
		.strip .next { display: none; }
		.strip .unit { position: absolute; width: 1px; height: 1px; overflow: hidden; clip: rect(0 0 0 0); white-space: nowrap; }
	}
</style>
