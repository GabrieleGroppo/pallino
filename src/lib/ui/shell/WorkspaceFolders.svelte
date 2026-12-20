<script lang="ts">
	import { page } from '$app/state';
	import SpaceIcon from '$lib/ui/spaces/SpaceIcon.svelte';
	import Icon from '$lib/ui/components/Icon.svelte';
	import { shell } from '$lib/ui/context';
	import { ALL, keptView, sectionHref, spacesHref, type Scope, type Section } from '$lib/ui/navigation';
	import { projectIconName } from '$lib/ui/projects/projectIcons';
	import { spaceStyle } from '$lib/ui/theme/palettes';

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
				<span class="folder" aria-hidden="true">
					<span class="face" class:marked={'space' in entry}>
						{#if 'space' in entry}
							<SpaceIcon space={entry.space} size={20} />
						{:else if entry.icon && entry.icon !== 'folder'}
							<Icon name={entry.icon} size={20} />
						{/if}
					</span>
				</span>
				<span class="label">
					<strong>{entry.name}</strong>
					<small>{entry.count} {entry.id === 'spaces' ? (entry.count === 1 ? 'space' : 'spaces') : tasks ? (entry.count === 1 ? 'open task' : 'open tasks') : (entry.count === 1 ? 'note' : 'notes')}</small>
				</span>
				<span class="next"><Icon name="chevronRight" size={16} /></span>
			</a>
		{/each}
	</nav>
{/if}

<style>
	.folders {
		display: grid;
		grid-template-columns: repeat(auto-fill, minmax(min(100%, 270px), 1fr));
		gap: 12px;
	}
	.root { grid-template-columns: repeat(3, minmax(0, 1fr)); margin-top: 28px; gap: 16px; }
	.strip {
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
	.folder {
		position: relative;
		flex: none;
		width: 1em;
		height: .72em;
		margin-top: .11em;
		font-size: 46px;
		border-radius: .07em .09em .09em .09em;
		background: var(--main);
		box-shadow: 0 2px 3px #241d171a;
	}
	.root .folder { font-size: 60px; }
	.strip .folder { font-size: 39px; }
	.folder::before, .folder::after {
		content: '';
		position: absolute;
		background: var(--main);
	}
	.folder::before {
		inset: -.11em 52% 80% 0;
		border-radius: .08em .12em 0 0;
		transform: skewX(26deg);
		transform-origin: left bottom;
		left: .055em;
	}
	.folder::after {
		inset: .095em .066em 20%;
		background: #fffdfa;
		border-radius: .045em;
		box-shadow: 0 -.044em color-mix(in srgb, var(--main) 30%, white);
		transition: transform .18s ease;
	}
	.face {
		position: absolute;
		z-index: 1;
		inset: .15em 0 0;
		display: grid;
		place-items: center;
		border-radius: .065em .065em .09em .09em;
		background: linear-gradient(color-mix(in srgb, var(--main) 48%, white), color-mix(in srgb, var(--main) 76%, white));
		box-shadow: inset 0 1px #ffffff42, 0 -1px 2px #241d1714;
		color: color-mix(in srgb, var(--main) 68%, #241d17);
		transform-origin: bottom;
		transition: transform .18s ease;
	}
	.face.marked {
		background: linear-gradient(color-mix(in srgb, var(--main) 22%, white), color-mix(in srgb, var(--main) 45%, white));
	}
	.face :global(.shape) { width: .44em; height: .44em; }
	.face :global(svg) { width: .39em; height: .39em; }
	@media (prefers-reduced-motion: no-preference) {
		a:hover .face { transform: perspective(4em) rotateX(-19deg); }
		a:hover .folder::after { transform: translateY(-.05em); }
	}
	@media (max-width: 940px) {
		.root a { padding: 14px; gap: 11px; }
		.root .folder { font-size: 41px; }
		.root .next { display: none; }
	}
	@media (max-width: 700px) {
		.folders { gap: 8px; grid-template-columns: repeat(2, minmax(0, 1fr)); }
		.root { margin-top: 20px; grid-template-columns: repeat(3, minmax(0, 1fr)); }
		a, .root a { padding: 13px 10px; gap: 9px; }
		.strip { margin-top: 12px; }
		.strip a { flex: 1 0 147px; padding: 9px 10px; }
		.next { display: none; }
		.folder, .strip .folder { font-size: 32px; }
		.root .folder { font-size: 37px; }
		strong, .root strong { font-size: 14px; }
		small { font-size: 11px; }
	}
	@media (max-width: 520px) {
		.root a { flex-direction: column; align-items: flex-start; padding-inline: 8px; }
	}
	@media (max-width: 355px) {
		.folders:not(.root) { grid-template-columns: 1fr; }
	}
</style>
